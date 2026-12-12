# ISO26-ISO2-A1.01

## Build and run

You need JDK 21 and Maven. With GNU make (Linux, macOS, WSL, or Git Bash with make):

| Command | What it does |
|---|---|
| `make` | List the targets |
| `make build` | Compile all modules and install them in `~/.m2` (no tests) |
| `make test` | Clean build with all tests and coverage |
| `make run` | Build, then start the server and the client together (Ctrl+C stops both) |
| `make server` | Start only the server, http://localhost:8080 (run `make build` first) |
| `make client` | Start only the web client, http://localhost:8081 (run `make build` first) |

After a fresh clone, `make server` and `make client` fail until `make build` has installed the modules.

After `make run`, open http://localhost:8081/ to see the start page with a link to every use case. You can change the demo user there.

How to use the application, page by page and for each kind of user: [User manual](docs/user-manual/README.md).

Without make, the same steps in two terminals:

```
mvn install -DskipTests
cd sescam-server-app && mvn org.springframework.boot:spring-boot-maven-plugin:3.4.0:run -Dspring-boot.run.main-class=com.sescam.radiodiagnostics.server.SescamServerApplication
cd sescam-client-app && mvn org.springframework.boot:spring-boot-maven-plugin:3.4.0:run
```
