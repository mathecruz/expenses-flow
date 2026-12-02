MVN := ./mvnw -B
FORMATTER := net.revelc.code.formatter:formatter-maven-plugin
IMPSORT := net.revelc.code:impsort-maven-plugin

.PHONY: format check build services run-gdg gdg dev-gdg

## format: format the code and sort imports
format:
	$(MVN) $(FORMATTER):format $(IMPSORT):sort

## check: fail if the code is not formatted or imports are not sorted (what CI runs)
check:
	$(MVN) $(FORMATTER):validate $(IMPSORT):check

## build: package the app (clean, so classes from moved or deleted sources do not linger in target/)
build:
	$(MVN) clean package

## services: start PostgreSQL, LocalStack and Jaeger from docker-compose
services:
	docker-compose up -d

## run-gdg: run the packaged app with the gdg profile (from the project root, so .env is picked up)
run-gdg:
	java -Dquarkus.profile=gdg -jar target/quarkus-app/quarkus-run.jar

## gdg: start the services, build, and run with the gdg profile
gdg: services build run-gdg

## dev-gdg: start the services and run in dev mode with the gdg profile on top of dev (gdg wins on conflicts)
dev-gdg: services
	./mvnw quarkus:dev -Dquarkus.profile=dev,gdg
