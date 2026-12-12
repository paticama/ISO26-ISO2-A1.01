# ISO26-ISO2-A1.01

## Build and run

You need JDK 21 and Maven. With GNU make (Linux, macOS, WSL, or Git Bash with make):

| Command | What it does |
|---|---|
| `make` | List the targets |
| `make build` | Compile all modules and install them in `~/.m2` (no tests) |
| `make test` | Clean build with all tests and coverage |
| `make run` | Build, then start the server and the client together (Ctrl+C stops both) |
| `make server` | Start only the server, http://localhost:8080 |
| `make client` | Start only the web client, http://localhost:8081 |

After `make run`, open http://localhost:8081/demo-actor, choose a demo user and go to a page such as `/bookings`, `/worklist` or `/patients`.

Without make, the same steps in two terminals:

```
mvn install -DskipTests
cd sescam-server-app && mvn org.springframework.boot:spring-boot-maven-plugin:3.4.0:run -Dspring-boot.run.main-class=com.sescam.radiodiagnostics.server.SescamServerApplication
cd sescam-client-app && mvn org.springframework.boot:spring-boot-maven-plugin:3.4.0:run
```
