#!/bin/bash
# =============================================================================
# Tempest - Build All Script
# =============================================================================
# Builds all Maven modules in dependency order:
#   libs:    tempest-common, tempest-domain, tempest-temporal (independent of each other)
#   apps:    tempest-api (REST/CRUD) + ims/oms/wms/sms-worker (Temporal workers)
# Run this before starting Docker Compose.
#
# Usage: ./build-all.sh
# =============================================================================

set -e  # Exit on error

GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m'

echo -e "${BLUE}=============================================${NC}"
echo -e "${BLUE}  Tempest - Building All Modules${NC}"
echo -e "${BLUE}=============================================${NC}"
echo ""

# Run from the repo root so the module paths below resolve wherever the script is called from.
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

# The apps depend on the shared libraries through the local .m2 repository, so the libraries are installed first
# (in dependency order) and the apps are only packaged.
LIBS=(tempest-common tempest-domain tempest-temporal)
APPS=(tempest-api ims-worker oms-worker wms-worker sms-worker)

build_step=1
total_steps=$(( ${#LIBS[@]} + ${#APPS[@]} ))

# Use the module's Maven wrapper when it has one, otherwise the installed mvn.
maven() {
	if [[ -x ./mvnw ]]; then
		./mvnw "$@"
	else
		mvn "$@"
	fi
}

# Builds one module with the given Maven goal (install or package), printing its progress as [step/total].
# Runs in a subshell so the cd does not leak, and set -e stops the whole script if the build fails.
build_module() {
	local module=$1 maven_goal=$2

	echo -e "${YELLOW}[$build_step/$total_steps] Building $module ($maven_goal)...${NC}"

	(cd "$module" && maven clean "$maven_goal" -DskipTests -q)

	echo -e "${GREEN}✓ $module${NC}"

	build_step=$((build_step+1))
}

for module in "${LIBS[@]}"; do
	build_module "$module" install
done

for module in "${APPS[@]}"; do
	build_module "$module" package
done

echo ""
echo -e "${GREEN}=============================================${NC}"
echo -e "${GREEN}  All modules built successfully!${NC}"
echo -e "${GREEN}=============================================${NC}"
echo ""
echo -e "Next steps:"
echo -e "  1. Run Temporal >= 1.32 on localhost:7233 with activity.enableCallbacks=true (see README)"
echo -e "  2. Run ${BLUE}./scripts/temporal-setup.sh${NC} once to create the namespaces and Nexus endpoints"
echo -e "  3. Run ${BLUE}docker compose up -d --build${NC} to start postgres, tempest-api, the 4 workers, and the UI"
echo -e "  4. Access the UI at ${BLUE}http://localhost:3001${NC}"
echo ""
