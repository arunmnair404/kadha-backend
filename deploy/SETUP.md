# One-time setup for automatic deployment

Deployment runs from GitHub Actions to Google Cloud Run in project `kadha-store-prod`, region `asia-south1`.
Run these steps once. Replace the placeholders in angle brackets.

## 1. Google Cloud: container registry and secrets

```powershell
gcloud config set project kadha-store-prod
gcloud services enable iam.googleapis.com iamcredentials.googleapis.com sts.googleapis.com
gcloud artifacts repositories create kadha --repository-format=docker --location=asia-south1

# Secrets (you type the values when prompted; they are not written to any file)
$pw = Read-Host "Admin password" -AsSecureString
[Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($pw)) | gcloud secrets create kadha-admin-password --data-file=-
$mp = Read-Host "Gmail App Password" -AsSecureString
[Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($mp)) | gcloud secrets create kadha-mail-password --data-file=-
```

The database password `kadha-db-password` already exists.

## 2. Google Cloud: deploy identity (no keys stored in GitHub)

```powershell
gcloud iam service-accounts create github-deployer --display-name="GitHub deployer"
$SA = "github-deployer@kadha-store-prod.iam.gserviceaccount.com"
foreach ($role in "roles/run.admin","roles/artifactregistry.writer","roles/iam.serviceAccountUser","roles/cloudsql.client","roles/secretmanager.secretAccessor") {
  gcloud projects add-iam-policy-binding kadha-store-prod --member="serviceAccount:$SA" --role=$role --condition=None
}

gcloud iam workload-identity-pools create github --location=global --display-name="GitHub"
gcloud iam workload-identity-pools providers create-oidc github-provider --location=global --workload-identity-pool=github `
  --issuer-uri="https://token.actions.githubusercontent.com" `
  --attribute-mapping="google.subject=assertion.sub,attribute.repository=assertion.repository" `
  --attribute-condition="assertion.repository == 'arunmnair404/kadha-backend'"

$PROJECT_NUMBER = gcloud projects describe kadha-store-prod --format="value(projectNumber)"
gcloud iam service-accounts add-iam-policy-binding $SA --role=roles/iam.workloadIdentityUser `
  --member="principalSet://iam.googleapis.com/projects/$PROJECT_NUMBER/locations/global/workloadIdentityPools/github/attribute.repository/arunmnair404/kadha-backend"

# The value you need for GCP_WORKLOAD_IDENTITY_PROVIDER:
gcloud iam workload-identity-pools providers describe github-provider --location=global --workload-identity-pool=github --format="value(name)"
```

Give the Cloud Run runtime service account access to the secrets and the database. Its default is the project's compute account.

```powershell
$RUNTIME = "$PROJECT_NUMBER-compute@developer.gserviceaccount.com"
foreach ($role in "roles/secretmanager.secretAccessor","roles/cloudsql.client") {
  gcloud projects add-iam-policy-binding kadha-store-prod --member="serviceAccount:$RUNTIME" --role=$role --condition=None
}
```

## 3. GitHub: secrets and variables

Repository `kadha-backend` → Settings → Secrets and variables → Actions.

Secrets:
- `GCP_WORKLOAD_IDENTITY_PROVIDER`: the provider name printed in step 2.
- `GCP_DEPLOY_SERVICE_ACCOUNT`: `github-deployer@kadha-store-prod.iam.gserviceaccount.com`
- `FRONTEND_READ_TOKEN`: a fine-grained token that can read `kadha-frontend` (Contents: read).

Variables:
- `MAIL_USERNAME`: your Gmail address.
- `MAIL_FROM`: the same address.

Repository `kadha-frontend` → Settings → Secrets → Actions:
- `BACKEND_DISPATCH_TOKEN`: a fine-grained token that can run workflows and write to `kadha-backend` (Contents: read and write).

## 4. Deploy

Push to `kadha-backend` main, or run the "Deploy backend" workflow from the Actions tab. Pushes to `kadha-frontend` main redeploy the backend automatically.

The service is set to allow public access, because it's the storefront. Remove `--allow-unauthenticated` from the workflow if you want it private.
