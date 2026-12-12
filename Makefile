# Shortcuts to build, test and run the SESCAM project.
# Needs GNU make, Maven and JDK 21 (on Windows: WSL or Git Bash with make).
# Type "make" to see the targets.

MVN ?= mvn
# Lets Mockito run on JDKs newer than 21; harmless on JDK 21.
TEST_FLAGS ?= -Dnet.bytebuddy.experimental=true
# server-app has two main classes (see #258); this is the one that wires all modules.
SERVER_MAIN ?= com.sescam.radiodiagnostics.server.SescamServerApplication
BOOT_PLUGIN ?= org.springframework.boot:spring-boot-maven-plugin:3.4.0

.DEFAULT_GOAL := help
.PHONY: help build test server client run clean

help: ## Show this list
	@grep -E '^[a-z]+:.*## ' $(MAKEFILE_LIST) | awk -F':.*## ' '{printf "  make %-7s %s\n", $$1, $$2}'

build: ## Compile all modules and install them in ~/.m2 (no tests)
	$(MVN) install -DskipTests

test: ## Clean build with all tests and JaCoCo coverage
	$(MVN) clean verify $(TEST_FLAGS)

server: ## Start the server (REST API) on http://localhost:8080 (run "make build" first)
	cd sescam-server-app && $(MVN) $(BOOT_PLUGIN):run -Dspring-boot.run.main-class=$(SERVER_MAIN)

client: ## Start the web client on http://localhost:8081/demo-actor (run "make build" first)
	cd sescam-client-app && $(MVN) $(BOOT_PLUGIN):run

run: build ## Build, then start server and client together (Ctrl+C stops both)
	$(MAKE) -j2 server client

clean: ## Delete the target folders
	$(MVN) clean
