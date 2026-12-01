# Kubernetes Secrets Management (Bitnami Sealed Secrets)

Kefir uses **Bitnami Sealed Secrets** so that only encrypted `SealedSecret` manifests are ever committed to Git. Plaintext secret filenames (`**/kefir-secrets.yaml`, `**/kefir-postgres-secret.yaml`, `**/postgres-secret.yaml`, `**/db-credentials.yaml`) are blocked in `.gitignore`.

## 1. Prerequisites

1. **Install the Sealed Secrets controller** in your cluster:
   ```bash
   kubectl apply -f https://github.com/bitnami-labs/sealed-secrets/releases/download/v0.27.3/controller.yaml
   ```
   *(Or via Helm: `helm repo add sealed-secrets https://bitnami-labs.github.io/sealed-secrets && helm install sealed-secrets sealed-secrets/sealed-secrets -n kube-system`.)*
2. **Install the `kubeseal` CLI** locally:
   ```bash
   brew install kubeseal
   ```

## 2. Generating & Applying Sealed Secrets

Run `seal-secrets.sh` to generate cryptographically random credentials (or pass explicit `JWT_SECRET` / `POSTGRES_PASSWORD` env vars) and seal them against the cluster's public key without writing plaintext to disk:

```bash
cd devops/k8s
./seal-secrets.sh
```

To seal offline using an exported public certificate:

```bash
kubeseal --fetch-cert \
  --controller-name=sealed-secrets-controller \
  --controller-namespace=kube-system > pub-sealed-secrets.pem

CERT_FILE=./pub-sealed-secrets.pem ./seal-secrets.sh
```

Commit the resulting `devops/k8s/kefir-secrets-sealed.yaml` and `devops/k8s/kefir-postgres-secret-sealed.yaml`, then apply the manifests:

```bash
kubectl apply -f devops/k8s/
```

The controller decrypts them at runtime into the `kefir-secrets` and `kefir-postgres-secret` `Secret` objects referenced by `kefir-backend-deployment.yaml` and `postgres.yaml`.

## 3. Credential Rotation Procedure

1. Rotate the PostgreSQL password inside the running database (if preserving existing data) or update it alongside `JWT_SECRET`.
2. Re-run `./seal-secrets.sh` with the new values (or let it generate new random ones):
   ```bash
   JWT_SECRET="<new-jwt-secret>" POSTGRES_PASSWORD="<new-db-password>" ./seal-secrets.sh
   ```
3. Commit and apply the updated `*-sealed.yaml` files:
   ```bash
   kubectl apply -f devops/k8s/kefir-secrets-sealed.yaml -f devops/k8s/kefir-postgres-secret-sealed.yaml
   ```
4. Restart the backend deployment so pods pick up the rotated secrets:
   ```bash
   kubectl rollout restart deployment/kefir-backend
   ```