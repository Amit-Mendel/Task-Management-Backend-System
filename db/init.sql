-- Creates the TaskDB database and tables if they don't exist yet.
-- Runs automatically on `docker compose up` (db-init service).
IF DB_ID('TaskDB') IS NULL
    CREATE DATABASE TaskDB;
GO

USE TaskDB;
GO

IF OBJECT_ID('employees') IS NULL
CREATE TABLE employees (
    id_number     INT           PRIMARY KEY,
    first_name    NVARCHAR(100) NOT NULL,
    last_name     NVARCHAR(100) NOT NULL,
    role          NVARCHAR(20)  NOT NULL,
    working_since INT
);
GO

IF OBJECT_ID('tasks') IS NULL
CREATE TABLE tasks (
    task_id              INT IDENTITY(1,1) PRIMARY KEY,
    task_description     NVARCHAR(500) NOT NULL,
    status               NVARCHAR(50)  NOT NULL,
    started              INT,
    creator_id           INT NOT NULL REFERENCES employees(id_number),
    assigned_employee_id INT NOT NULL REFERENCES employees(id_number),
    parent_task_id       INT NULL REFERENCES tasks(task_id)
);
GO
