# Task Management Backend

A backend for managing employees and tasks, written in Java with SQL Server. It runs with Docker Compose, and I wrote API tests for it in Python with Pytest.

Each employee has a role (Admin, Manager, Employee or Viewer), and the system checks permissions on every action. For example, a Viewer can't create tasks. A task can have subtasks, and it can't be marked as Done until all of its subtasks are done.

**Stack:** Java 21, SQL Server, Docker Compose, Gson, Python, Pytest

## How it's built

The Java code is in `src/Management`. `Main.java` starts the server and loads the existing data from the database, `TaskManager` holds the business logic, `Permissions` decides who can do what, and `DBTest` handles everything related to SQL. I implemented the subtask queue myself as a linked list (`LinkedListQueue`).

The database schema is in `db/init.sql` and is created automatically the first time you run the project.

## Running it

You need Docker Desktop.

```bash
docker compose up --build
```

The server runs at `http://localhost:8080`. The data is kept between runs. To start over with an empty database, run `docker compose down -v`.

## API

- `GET /api/employees` returns all employees
- `POST /api/employees` adds an employee (returns 409 if the ID already exists)
- `POST /api/tasks` adds a task (returns 400 if the employee doesn't have permission)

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

## Tests

While the server is running:

```bash
pip install -r requirements.txt
python -m pytest test_system.py -v
```

There are also two load tests, `stress_test.py` and `stress_test_tasks.py`, that send hundreds of requests to the server.
