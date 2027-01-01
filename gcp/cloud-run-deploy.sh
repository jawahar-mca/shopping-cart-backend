#!/usr/bin/env bash
set -euo pipefail

# Enterprise deployment script for Google Cloud Run + Cloud SQL PostgreSQL + BigQuery.
# Prerequisites:
#   - gcloud CLI authenticated (`gcloud auth login`)
#   - Cloud SQL PostgreSQL instance created with schemas from docker/init-schema.sql
#   - BigQuery dataset/table created from gcp/bigquery-schema.sql
#   - DB password stored in Secret Manager as `shopping-db-password`
#
# Required env vars:
#   GCP_PROJECT_ID, CLOUD_SQL_INSTANCE (format: project:region:instance)
# Optional env vars:
#   GCP_REGION (default: us-east1)
#   FIREBASE_PROJECT_ID (default: shoppingcart-bf4da)
#   BIGQUERY_DATASET (default: shopping_analytics)
#   BIGQUERY_TABLE (default: order_events)
#   ALLOWED_ORIGINS (default: https://localhost:5173)

PROJECT_ID="${GCP_PROJECT_ID:?Set GCP_PROJECT_ID}"
REGION="${GCP_REGION:-us-east1}"
CLOUD_SQL_INSTANCE="${CLOUD_SQL_INSTANCE:?Set CLOUD_SQL_INSTANCE (project:region:instance)}"
FIREBASE_PROJECT_ID="${FIREBASE_PROJECT_ID:-shoppingcart-bf4da}"
BIGQUERY_DATASET="${BIGQUERY_DATASET:-shopping_analytics}"
BIGQUERY_TABLE="${BIGQUERY_TABLE:-order_events}"
ALLOWED_ORIGINS="${ALLOWED_ORIGINS:-http://localhost:5173}"
DB_NAME="${POSTGRES_DB:-shopping_db}"
DB_USER="${DB_USERNAME:-postgres}"

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

gcloud config set project "${PROJECT_ID}"

deploy_domain_service() {
  local service="$1"
  local schema="$2"
  local extra_env="${3:-}"

  local db_url="jdbc:postgresql:///${DB_NAME}?cloudSqlInstance=${CLOUD_SQL_INSTANCE}&socketFactory=com.google.cloud.sql.postgres.SocketFactory&currentSchema=${schema}"

  echo "==> Deploying ${service} (schema=${schema})..."
  local env_vars="SPRING_PROFILES_ACTIVE=prod,DB_URL=${db_url},DB_USERNAME=${DB_USER},FIREBASE_PROJECT_ID=${FIREBASE_PROJECT_ID}"
  if [[ -n "${extra_env}" ]]; then
    env_vars="${env_vars},${extra_env}"
  fi

  gcloud run deploy "${service}" \
    --source "${ROOT_DIR}/${service}" \
    --region "${REGION}" \
    --platform managed \
    --allow-unauthenticated \
    --add-cloudsql-instances "${CLOUD_SQL_INSTANCE}" \
    --set-secrets "DB_PASSWORD=shopping-db-password:latest" \
    --set-env-vars "${env_vars}" \
    --min-instances 0 \
    --max-instances 5 \
    --memory 512Mi \
    --cpu 1 \
    --quiet

  gcloud run services describe "${service}" --region "${REGION}" --format="value(status.url)"
}

PRODUCT_URL="$(deploy_domain_service product-service product_schema)"
INVENTORY_URL="$(deploy_domain_service inventory-service inventory_schema)"
CART_URL="$(deploy_domain_service cart-service cart_schema)"
ORDER_URL="$(deploy_domain_service order-service order_schema "INVENTORY_SERVICE_URL=${INVENTORY_URL},GCP_PROJECT_ID=${PROJECT_ID},BIGQUERY_ENABLED=true,BIGQUERY_DATASET=${BIGQUERY_DATASET},BIGQUERY_TABLE=${BIGQUERY_TABLE}")"

echo "==> Deploying api-gateway..."
gcloud run deploy api-gateway \
  --source "${ROOT_DIR}/api-gateway" \
  --region "${REGION}" \
  --platform managed \
  --allow-unauthenticated \
  --set-env-vars "SPRING_PROFILES_ACTIVE=prod,FIREBASE_PROJECT_ID=${FIREBASE_PROJECT_ID},ALLOWED_ORIGINS=${ALLOWED_ORIGINS},PRODUCT_SERVICE_URL=${PRODUCT_URL},INVENTORY_SERVICE_URL=${INVENTORY_URL},CART_SERVICE_URL=${CART_URL},ORDER_SERVICE_URL=${ORDER_URL}" \
  --min-instances 0 \
  --max-instances 5 \
  --memory 512Mi \
  --cpu 1 \
  --quiet

GATEWAY_URL="$(gcloud run services describe api-gateway --region "${REGION}" --format="value(status.url)")"

echo ""
echo "Deployment complete:"
echo "  api-gateway:       ${GATEWAY_URL}"
echo "  product-service:   ${PRODUCT_URL}"
echo "  inventory-service: ${INVENTORY_URL}"
echo "  cart-service:      ${CART_URL}"
echo "  order-service:     ${ORDER_URL}"
echo ""
echo "Ensure the order-service Cloud Run service account has roles/bigquery.dataEditor on dataset ${BIGQUERY_DATASET}."
