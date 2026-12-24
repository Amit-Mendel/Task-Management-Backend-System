# Task Management Backend

A backend for managing employees and tasks, written in Java with SQL Server. It runs with Docker Compose, and I wrote API tests for it in Python with Pytest.

Each employee has a role (Admin, Manager, Employee or Viewer), and the system checks permissions on every action. For example, a Viewer can't create tasks. A task can have subtasks, and it can't be marked as Done until all of its subtasks are done.

**Stack:** Java 21, SQL Server, Docker Compose, Gson, Python, Pytest

## How it's built

The Java code is in `src/Management`. `Main.java` starts the server and loads the existing data from the database, `TaskManager` holds the business logic, `Permissions` decides who can do what, and `DBTest` handles everything related to SQL. I implemented the subtask queue myself as a linked list (`LinkedListQueue`).

The database schema is in `db/init.sql` and is created automatically the first time you run the project.

## Running it

You need Docker Desktop.

1. Copy `.env.example` to `.env` and choose your own database password (SQL Server requires at least 8 characters with upper-case, lower-case, digits and symbols). The `.env` file is ignored by git, so your password is never committed.
2. Start everything:

```bash
docker compose up --build
```

The server runs at `http://localhost:8080` and is only reachable from your own computer. The data is kept between runs. To start over with an empty database (for example after changing the password), run `docker compose down -v`.

If you run `Main` or `DBTest` from an IDE instead of Docker, set `DB_PASSWORD` (and `DB_HOST=localhost`) as environment variables in the run configuration.

## API

Employees:

- `GET /api/employees` returns all employees
- `POST /api/employees` adds an employee (409 if the ID already exists, 400 if the data is invalid)

Tasks (the acting employee is passed as `employee_id`):

| Method | Path | What it does |
|---|---|---|
| `POST` | `/api/tasks` | creates a task, returns its `task_id` (400 if the creator doesn't exist, 403 if the role may not create tasks) |
| `GET` | `/api/tasks` | lists all tasks |
| `GET` | `/api/tasks/{id}` | returns one task (404 if it doesn't exist) |
| `PATCH` | `/api/tasks/{id}/status` | body `{"employee_id", "status"}`; 403 without permission, 409 if the task still has open subtasks |
| `PUT` | `/api/tasks/{id}/assignee` | body `{"employee_id", "assignee_id"}`; Admin and Manager only |
| `POST` | `/api/tasks/{id}/subtasks` | body is a task JSON; Admin and Manager only |
| `DELETE` | `/api/tasks/{id}?employee_id=N` | Admin and Manager only |

Example of adding an employee:

```json
{
  "id_number": 1001,
  "first_name": "Sara",
  "last_name": "Levi",
  "role": { "role": "MANAGER", "salary": 20000, "desc": "Team lead" },
  "working_since": 2022
}
```

## Security notes

This is a learning project, not a production system. Known limitations:

- There is no authentication. The acting employee is just an ID in the request, so anyone who can reach the server can pretend to be anyone. The server therefore only listens on `127.0.0.1`.
- The app connects to the database as `sa`. A real system would use a user with limited rights.
- Some error responses include the Java exception message.
- Input validation is minimal (for example, negative employee IDs are accepted).
- Database credentials come from environment variables (`.env`) and are not stored in the code.

## Tests

The main automated test suite is a separate repository: [Task-Management-QA-Automation](https://github.com/Amit-Mendel/Task-Management-QA-Automation) (Python, pytest, requests, and SQL verification).

This repository also contains an older script, `test_system.py`, and two load tests, `stress_test.py` and `stress_test_tasks.py`. While the server is running:

```bash
pip install -r requirements.txt
python -m pytest test_system.py -v
```
