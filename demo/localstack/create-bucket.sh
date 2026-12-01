#!/bin/sh
# Runs inside LocalStack when it is ready; Dev Services does not create buckets on a reused container.
awslocal s3 mb s3://guru-quarkus-expense-flow
# The web UI uploads straight to the pre-signed URL from the browser
awslocal s3api put-bucket-cors --bucket guru-quarkus-expense-flow --cors-configuration '{
  "CORSRules": [{"AllowedOrigins": ["*"], "AllowedMethods": ["GET", "PUT"], "AllowedHeaders": ["*"]}]
}'
