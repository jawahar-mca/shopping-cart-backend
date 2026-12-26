-- Google BigQuery DDL for shopping-cart-backend analytics.
-- Run in BigQuery Console or via:
--   bq query --use_legacy_sql=false < gcp/bigquery-schema.sql
-- Replace `your-gcp-project-id` if needed.

CREATE SCHEMA IF NOT EXISTS `shopping_analytics`
OPTIONS (
  location = "US",
  description = "Analytics dataset for shopping-cart-backend order events"
);

CREATE TABLE IF NOT EXISTS `shopping_analytics.order_events` (
  order_id INT64 NOT NULL,
  user_id STRING NOT NULL,
  status STRING NOT NULL,
  total_amount FLOAT64 NOT NULL,
  item_count INT64 NOT NULL,
  total_units INT64 NOT NULL,
  currency STRING NOT NULL,
  order_timestamp TIMESTAMP NOT NULL,
  items ARRAY<STRUCT<
    product_id INT64,
    product_name STRING,
    unit_price FLOAT64,
    quantity INT64,
    line_total FLOAT64
  >>
)
PARTITION BY DATE(order_timestamp)
CLUSTER BY status, user_id
OPTIONS (
  description = "Order events streamed from order-service (PII email intentionally excluded)"
);

-- Daily revenue rollup view
CREATE OR REPLACE VIEW `shopping_analytics.daily_revenue` AS
SELECT
  DATE(order_timestamp) AS order_date,
  status,
  COUNT(DISTINCT order_id) AS order_count,
  SUM(total_units) AS units_sold,
  ROUND(SUM(total_amount), 2) AS gross_revenue_usd,
  ROUND(AVG(total_amount), 2) AS avg_order_value_usd
FROM `shopping_analytics.order_events`
GROUP BY order_date, status
ORDER BY order_date DESC;

-- Top-selling products view
CREATE OR REPLACE VIEW `shopping_analytics.top_products` AS
SELECT
  item.product_id,
  item.product_name,
  SUM(item.quantity) AS total_units_sold,
  ROUND(SUM(item.line_total), 2) AS total_revenue_usd,
  COUNT(DISTINCT e.order_id) AS order_appearances
FROM `shopping_analytics.order_events` AS e,
UNNEST(e.items) AS item
GROUP BY item.product_id, item.product_name
ORDER BY total_revenue_usd DESC;
