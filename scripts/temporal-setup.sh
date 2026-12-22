#!/bin/bash
# =============================================================================
# Tempest - Temporal setup
# =============================================================================
# Creates what Tempest needs on your Temporal cluster. Safe to run repeatedly:
# anything that already exists is left alone.
#
#   Namespaces      tempest-wms (wave workflow), tempest-ims, tempest-oms, tempest-sms
#   Nexus endpoints tempest-ims -> tempest-ims / ims-tasks
#                   tempest-oms -> tempest-oms / oms-tasks
#                   tempest-sms -> tempest-sms / sms-tasks
#
# Requires the temporal CLI. Uses TEMPORAL_ADDRESS (default localhost:7233).
#
# The server must also be Temporal >= 1.32 with activity.enableCallbacks=true,
# because every Nexus operation is backed by a Standalone Activity. That is
# server configuration, so this script can only remind you about it.
# =============================================================================

set -euo pipefail

GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m'

ADDRESS="${TEMPORAL_ADDRESS:-localhost:7233}"

NAMESPACES=(tempest-wms tempest-ims tempest-oms tempest-sms)

# endpoint name | target namespace | target task queue
ENDPOINTS=(
	"tempest-ims|tempest-ims|ims-tasks"
	"tempest-oms|tempest-oms|oms-tasks"
	"tempest-sms|tempest-sms|sms-tasks"
)

# Endpoint creation is retried every 5 seconds, 12 times: up to a minute in total (see create_endpoint).
ENDPOINT_CREATE_ATTEMPTS=12
ENDPOINT_RETRY_DELAY_SECONDS=5

# Creates the namespace unless the cluster already has it, so the script can be re-run safely.
ensure_namespace() {
	local namespace=$1

	if temporal operator namespace describe --address "$ADDRESS" --namespace "$namespace" >/dev/null 2>&1; then
		echo -e "${GREEN}✓${NC} namespace ${namespace} already exists"
	else
		temporal operator namespace create --address "$ADDRESS" --namespace "$namespace" >/dev/null

		echo -e "${GREEN}+${NC} namespace ${namespace} created"
	fi
}

# A namespace created a moment ago can take a few seconds to reach the server's namespace cache, and endpoint creation
# fails until it does ("Namespace ... is not found"). So each endpoint is retried for up to a minute. Any other error
# is printed and fails straight away.
create_endpoint() {
	local name=$1 target_namespace=$2 target_queue=$3

	for attempt in $(seq 1 "$ENDPOINT_CREATE_ATTEMPTS"); do
		if output=$(temporal operator nexus endpoint create \
			--address "$ADDRESS" \
			--name "$name" \
			--target-namespace "$target_namespace" \
			--target-task-queue "$target_queue" 2>&1); then
			return 0
		fi

		if ! grep -q "is not found" <<< "$output"; then
			echo "$output"

			return 1
		fi

		sleep "$ENDPOINT_RETRY_DELAY_SECONDS"
	done

	echo "$output"

	return 1
}

# Creates the endpoint unless it already appears in the cluster's endpoint list.
# Each entry is "name|target namespace|target task queue" (see ENDPOINTS).
ensure_endpoint() {
	local entry=$1 existing_endpoints=$2
	local name target_namespace target_queue

	IFS='|' read -r name target_namespace target_queue <<< "$entry"

	if grep -q -w "$name" <<< "$existing_endpoints"; then
		echo -e "${GREEN}✓${NC} endpoint ${name} already exists"
	else
		create_endpoint "$name" "$target_namespace" "$target_queue"

		echo -e "${GREEN}+${NC} endpoint ${name} -> ${target_namespace} / ${target_queue}"
	fi
}

if ! command -v temporal >/dev/null 2>&1; then
	echo "The temporal CLI is required: brew install temporal"

	exit 1
fi

# Show which cluster we are talking to. This is informational only, so an unreachable cluster does not stop the script here;
# the namespace commands below will report the real error.
echo -e "${BLUE}Temporal at ${ADDRESS}${NC}"

temporal operator cluster system --address "$ADDRESS" | head -2 || true

echo ""

# Namespaces must exist before the endpoints that target them.
for namespace in "${NAMESPACES[@]}"; do
	ensure_namespace "$namespace"
done

# Listed once up front; an empty list (for example on a fresh cluster) just means every endpoint gets created.
existing_endpoints="$(temporal operator nexus endpoint list --address "$ADDRESS" 2>/dev/null || true)"

for entry in "${ENDPOINTS[@]}"; do
	ensure_endpoint "$entry" "$existing_endpoints"
done

echo ""
echo -e "${YELLOW}Reminder:${NC} the server must be Temporal >= 1.32 with activity.enableCallbacks=true."
echo -e "For a local dev server, start it like this:"
echo ""
echo "  temporal server start-dev --ip 0.0.0.0 --ui-port 8080 \\"
echo "    --dynamic-config-value activity.enableCallbacks=true \\"
echo "    --namespace tempest-wms --namespace tempest-ims --namespace tempest-oms --namespace tempest-sms"
echo ""
