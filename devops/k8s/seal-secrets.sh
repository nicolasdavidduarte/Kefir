#!/usr/bin/env bash
set -euo pipefail

# Generates SealedSecret manifests for Kefir using Bitnami kubeseal.
# Plaintext secrets are never written to disk.
#
# Usage:
#   ./seal-secrets.sh
#   JWT_SECRET=... POSTGRES_PASSWORD=... ./seal-secrets.sh
#   CERT_FILE=./pub-sealed-secrets.pem ./seal-secrets.sh

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
NAMESPACE="${NAMESPACE:-default}"
CONTROLLER_NAME="${CONTROLLER_NAME:-sealed-secrets-controller}"
CONTROLLER_NAMESPACE="${CONTROLLER_NAMESPACE:-kube-system}"
CERT_FILE="${CERT_FILE:-}"

for cmd in kubectl kubeseal openssl; do
  if ! command -v "$cmd" >/dev/null 2>&1; then
    echo "Error: '$cmd' is required but not installed." >&2
    exit 1
  fi
done

JWT_SECRET="${JWT_SECRET:-$(openssl rand -base64 32)}"
POSTGRES_PASSWORD="${POSTGRES_PASSWORD:-$(openssl rand -base64 24 | tr -d '/+=')}"

kubeseal_args=(
  --format yaml
  --namespace "$NAMESPACE"
)

if [[ -n "$CERT_FILE" ]]; then
  kubeseal_args+=(--cert "$CERT_FILE")
else
  kubeseal_args+=(
    --controller-name "$CONTROLLER_NAME"
    --controller-namespace "$CONTROLLER_NAMESPACE"
  )
fi

seal_secret() {
  local secret_name="$1"
  local literal_key="$2"
  local literal_val="$3"
  local out_file="${SCRIPT_DIR}/${secret_name}-sealed.yaml"

  kubectl create secret generic "$secret_name" \
    --namespace "$NAMESPACE" \
    --from-literal="${literal_key}=${literal_val}" \
    --dry-run=client -o yaml \
    | kubeseal "${kubeseal_args[@]}" > "$out_file"

  echo "Wrote ${out_file}"
}

seal_secret "kefir-secrets" "JWT_SECRET" "$JWT_SECRET"
seal_secret "kefir-postgres-secret" "POSTGRES_PASSWORD" "$POSTGRES_PASSWORD"
