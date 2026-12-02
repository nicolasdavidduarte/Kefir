# Running on Kubernetes

Kefir uses **Bitnami Sealed Secrets** so that only encrypted `SealedSecret` manifests are ever committed to Git. Plaintext secret filenames (`**/kefir-secrets.yaml`, `**/kefir-postgres-secret.yaml`, `**/postgres-secret.yaml`, `**/db-credentials.yaml`) are blocked in `.gitignore`.

## 1. Prerequisites

1. **Install the Sealed Secrets controller** in your cluster:
   ```bash
   kubectl apply -f https://github.com/bitnami-labs/sealed-secrets/releases/download/v0.27.3/controller.yaml
   ```
   *(Or via Helm: `helm repo add sealed-secrets https://bitnami-labs.github.io/sealed-secrets && helm install sealed-secrets sealed-secrets/sealed-secrets -n kube-system --set-string fullnameOverride=sealed-secrets-controller.))*
2. **Install the `kubeseal` CLI** locally:
   ```bash
   brew install kubeseal
   ```

## 2. Generating Sealed Secrets

Run `seal-secrets.sh` to generate cryptographically random credentials (or pass explicit `JWT_SECRET` / `POSTGRES_PASSWORD` env vars) and seal them against the cluster's public key without writing plaintext to disk:

```bash
   kubectl rollout status deployment/sealed-secrets-controller -n kube-system
   ./devops/k8s/seal-secrets.sh
```

To seal offline using an exported public certificate:

```bash
kubeseal --fetch-cert \
  --controller-name=sealed-secrets-controller \
  --controller-namespace=kube-system > pub-sealed-secrets.pem

CERT_FILE=./pub-sealed-secrets.pem ./seal-secrets.sh
```
Commit the resulting `devops/k8s/kefir-secrets-sealed.yaml` and `devops/k8s/kefir-postgres-secret-sealed.yaml`. The controller decrypts them at runtime into the `kefir-secrets` and `kefir-postgres-secret` `Secret` objects referenced by `kefir-backend-deployment.yaml` and `postgres.yaml`.


## 3. Applying the manifests and running the app

1. Apply the manifests with:
   ```bash
   kubectl apply -f devops/k8s/
   ```
   
2. Once all pods are ready, expose the frontend locally using port-forwarding:
   ```bash
   kubectl port-forward svc/kefir-frontend 8081:3000
   ```
   
3. Then access to Kefir at your favourite web browser:
   http://localhost:8081


## 4. Credential Rotation Procedure

1. Generate or choose the new credentials first and retain them in memory/shell variables (without leaving them in shell history if avoidable):
   ```bash
   NEW_JWT_SECRET="<new-jwt-secret>"
   NEW_POSTGRES_PASSWORD="<new-db-password>"
   ```
2. Re-run ./seal-secrets.sh passing those exact values—do not generate a different random POSTGRES_PASSWORD at this step:
   ```bash
   JWT_SECRET="$NEW_JWT_SECRET" POSTGRES_PASSWORD="$NEW_POSTGRES_PASSWORD" ./seal-secrets.sh
   ```
   Then apply NEW_POSTGRES_PASSWORD to the PostgreSQL password inside the running database (if preserving existing data).
3. Record the current resourceVersion of the target Secret (kefir-secrets) before applying, then commit and apply the updated *-sealed.yaml files:
   ```bash
   kubectl get secret kefir-secrets -o jsonpath='{.metadata.resourceVersion}'
   kubectl apply -f devops/k8s/kefir-secrets-sealed.yaml -f devops/k8s/kefir-postgres-secret-sealed.yaml
   ```
4. Wait until kefir-secrets is updated with the new JWT_SECRET value—do not rely solely on a pre-existing Synced=True condition on the SealedSecret, as it may already be True from a prior sync. Confirm that resourceVersion changed and that the decoded JWT_SECRET key matches the rotated value:
   ```bash
   kubectl get secret kefir-secrets -o jsonpath='{.data.JWT_SECRET}' | base64 -d; echo
   ```
5. Only after the target Secret reflects the new JWT_SECRET value, restart the backend deployment so pods pick up the rotated secrets:
   ```bash
   kubectl rollout restart deployment/kefir-backend
   ```