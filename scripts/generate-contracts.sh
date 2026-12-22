#!/bin/bash
# =============================================================================
# Tempest - Generate Nexus contract code
# =============================================================================
# Each Nexus service is defined once, as a language-neutral schema in contracts/.
# NexGen (github.com/temporalio/nexgen) turns each schema into Java twice: once
# for the service that handles it, and once for the wave workflow that calls it.
# The two sides share the schema file and nothing else.
#
#   contracts/ims.nexusrpc.yaml -> ims-worker (handler), wms-worker (caller)
#   contracts/oms.nexusrpc.yaml -> oms-worker (handler), wms-worker (caller)
#   contracts/sms.nexusrpc.yaml -> sms-worker (handler), wms-worker (caller)
#
# The generated code is committed, so you only need this after editing a schema.
# Every output folder holds only generated code and is wiped before generating,
# because NexGen never deletes the files of types you have removed.
#
# Requires nexgen on your PATH (developed against v0.2.13).
# =============================================================================

set -euo pipefail

GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m'

REPO_ROOT="$(cd "$(dirname "$0")/.." && pwd)"

if ! command -v nexgen > /dev/null; then
	echo "nexgen is not on your PATH. Download it from https://github.com/temporalio/nexgen/releases"

	exit 1
fi

# Generates one schema into one Java package. NexGen requires the package's last segment to match the
# output folder's name, so the folder is derived from the package rather than passed separately.
generate() {
	local schema=$1 module=$2 package=$3
	local output="$REPO_ROOT/$module/src/main/java/${package//.//}"

	rm -rf "$output"

	nexgen java --output "$output" --package-name "$package" "$REPO_ROOT/contracts/$schema"

	echo -e "${GREEN}✓${NC} $schema -> $module ($package)"
}

echo -e "${YELLOW}Generating with $(nexgen --version)${NC}"

generate ims.nexusrpc.yaml ims-worker app.tempest.ims.temporal.nexus.contract
generate oms.nexusrpc.yaml oms-worker app.tempest.oms.temporal.nexus.contract
generate sms.nexusrpc.yaml sms-worker app.tempest.sms.temporal.nexus.contract

generate ims.nexusrpc.yaml wms-worker app.tempest.wms.temporal.nexus.ims
generate oms.nexusrpc.yaml wms-worker app.tempest.wms.temporal.nexus.oms
generate sms.nexusrpc.yaml wms-worker app.tempest.wms.temporal.nexus.sms
