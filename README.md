# Backend Task Management System

A Java REST API for managing employees and tasks with role-based permissions, backed by SQL Server. Everything runs in Docker Compose, and there's an automated Python test suite.

**Tech stack:** Java 21 · SQL Server 2022 · Docker & Docker Compose · Gson · Python · Pytest · REST API

## Features

- **REST API** built on Java's built-in `HttpServer` (no framework)
- **Role-based permissions:** `Admin`, `MANAGER`, `Employee`, `Viewer`. For example, a Viewer can't create tasks, and only Admin/Manager can add subtasks.
- **Subtask dependencies:** a task can't be marked `Done` while any of its subtasks aren't done
- **Persistence:** employees and tasks are stored in SQL Server and loaded back into memory when the server starts
- **Automatic DB setup:** the database and tables are created on first run

## Project Structure

```text
├── src/Management/
│   ├── Main.java               # Boots the system, loads data from SQL, starts the REST API
│   ├── TaskManager.java        # Business logic: tasks, employees, permission checks
│   ├── Permissions.java        # Who is allowed to do what, per role
│   ├── DBTest.java             # SQL Server access (JDBC)
│   ├── Employee.java, Task.java, Role.java, Roles.java
│   ├── LinkedListQueue.java, Node.java   # Custom queue for subtasks
│   └── *Exception.java         # Permission / dependency errors
├── db/init.sql                 # Creates TaskDB and its tables
├── lib/                        # Gson + SQL Server JDBC driver
├── Dockerfile                  # Builds and runs the Java server
├── docker-compose.yml          # SQL Server + DB init + Java server
├── test_system.py              # Pytest API tests
├── stress_test.py              # Load test: creates 500 employees
└── stress_test_tasks.py        # Load test: creates 1000 tasks
```

## Run

Requires [Docker Desktop](https://www.docker.com/products/docker-desktop/).

```bash
docker compose up --build
```

This starts SQL Server, waits until it's ready, creates the database and tables, and then starts the API on `http://localhost:8080`. Data is kept in a Docker volume between restarts. To start from an empty database, run `docker compose down -v`.

The SA password defaults to `YourPassword123!`. To change it, copy `.env.example` to `.env` and set `DB_PASSWORD`.

## API

| Method | Endpoint | Description |
|---|---|---|
| GET | `/api/hello` | Health check |
| GET | `/api/employees` | List all employees |
| POST | `/api/employees` | Create an employee (`201`; `409` if the ID exists; `400` for invalid data) |
| POST | `/api/tasks` | Create a task (`201`; `400` if not permitted or invalid) |

**Create employee:**
```json
{
  "id_number": 1001,
  "first_name": "Sara",
  "last_name": "Levi",
  "role": { "role": "MANAGER", "salary": 20000, "desc": "Team lead" },
  "working_since": 2022
}
```

**Create task:**
```json
{
  "task": "Write API docs",
  "status": "To Do",
  "started": 2024,
  "creator": { "id_number": 1001 },
  "assignedEmployee": { "id_number": 1001 }
}
```

## Tests

With the server running:

```bash
pip install -r requirements.txt
python -m pytest test_system.py -v
python stress_test.py          # optional load test (employees)
python stress_test_tasks.py    # optional load test (tasks, run after stress_test.py)
```
