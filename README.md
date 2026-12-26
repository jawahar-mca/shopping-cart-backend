# shopping-cart-backend

Enterprise Java 25 + Spring Boot 4.2.1 microservices backend designed for local development with hot reload and deployment to Google Cloud Run, Cloud SQL (PostgreSQL), Firebase Auth, and Google BigQuery.

## Services & Ports

| Service | Port | Schema | Auth | Swagger UI |
| --- | --- | --- | --- | --- |
| `product-service` | `8081` | `product_schema` | Public read | `http://localhost:8081/swagger-ui.html` |
| `inventory-service` | `8082` | `inventory_schema` | Public read | `http://localhost:8082/swagger-ui.html` |
| `cart-service` | `8083` | `cart_schema` | Firebase JWT | `http://localhost:8083/swagger-ui.html` |
| `order-service` | `8084` | `order_schema` | Firebase JWT | `http://localhost:8084/swagger-ui.html` |
| `api-gateway` | `8080` | — | Edge JWT + CORS | `http://localhost:8080/swagger-ui.html` |

## Run Locally (One Terminal)

```bash
cp .env.example .env   # Optional local overrides
./run-all.sh start     # Starts PostgreSQL (Docker) + all 5 services sequentially
./run-all.sh status    # Check PIDs, health, and Swagger links
./run-all.sh logs      # Tail all logs (or: ./run-all.sh logs order-service)
./run-all.sh stop      # Stop all Java services gracefully
```

Each service includes `spring-boot-devtools` (`runtime`, `optional: true`) for automatic restart on recompile — similar to Vite hot reload for Java.

## Google Cloud Deployment & BigQuery

1. Apply BigQuery schema and analytics views:
   ```bash
   bq query --use_legacy_sql=false < gcp/bigquery-schema.sql
   ```
2. Store your Cloud SQL password in Secret Manager as `shopping-db-password`.
3. Ensure the `order-service` Cloud Run service account has `roles/bigquery.dataEditor` on `shopping_analytics`.
4. Deploy all 5 services:
   ```bash
   export GCP_PROJECT_ID="your-gcp-project-id"
   export CLOUD_SQL_INSTANCE="your-gcp-project-id:us-east1:your-pg-instance"
   export ALLOWED_ORIGINS="https://your-frontend-origin"
   ./gcp/cloud-run-deploy.sh
   ```

In production (`SPRING_PROFILES_ACTIVE=prod`), SQL logging and DevTools are disabled, Swagger UI defaults to off (`SWAGGER_ENABLED=false`), logs emit structured JSON for Cloud Logging, and `order-service` streams order events into BigQuery without storing user emails.
