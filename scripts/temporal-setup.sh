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

if ! command -v temporal >/dev/null 2>&1; then
	echo "The temporal CLI is required: brew install temporal"

	exit 1
fi

echo -e "${BLUE}Temporal at ${ADDRESS}${NC}"

temporal operator cluster system --address "$ADDRESS" | head -2 || true

echo ""

for namespace in "${NAMESPACES[@]}"; do
	if temporal operator namespace describe --address "$ADDRESS" --namespace "$namespace" >/dev/null 2>&1; then
		echo -e "${GREEN}✓${NC} namespace ${namespace} already exists"
	else
		temporal operator namespace create --address "$ADDRESS" --namespace "$namespace" >/dev/null

		echo -e "${GREEN}+${NC} namespace ${namespace} created"
	fi
done

existing_endpoints="$(temporal operator nexus endpoint list --address "$ADDRESS" 2>/dev/null || true)"

# A namespace created a moment ago can take a few seconds to reach the server's namespace cache, and endpoint creation
# fails until it does ("Namespace ... is not found"). So each endpoint is retried for up to a minute.
create_endpoint() {
	local name=$1 target_namespace=$2 target_queue=$3

	for attempt in $(seq 1 12); do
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

		sleep 5
	done

	echo "$output"

	return 1
}

for entry in "${ENDPOINTS[@]}"; do
	IFS='|' read -r name target_namespace target_queue <<< "$entry"

	if grep -q -w "$name" <<< "$existing_endpoints"; then
		echo -e "${GREEN}✓${NC} endpoint ${name} already exists"
	else
		create_endpoint "$name" "$target_namespace" "$target_queue"

		echo -e "${GREEN}+${NC} endpoint ${name} -> ${target_namespace} / ${target_queue}"
	fi
done

echo ""
echo -e "${YELLOW}Reminder:${NC} the server must be Temporal >= 1.32 with activity.enableCallbacks=true."
echo -e "For a local dev server, start it like this:"
echo ""
echo "  temporal server start-dev --ip 0.0.0.0 --ui-port 8080 \\"
echo "    --dynamic-config-value activity.enableCallbacks=true \\"
echo "    --namespace tempest-wms --namespace tempest-ims --namespace tempest-oms --namespace tempest-sms"
echo ""
