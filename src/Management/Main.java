package Management;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

public class Main {
	
    public static void main(String[] args) {
		
        System.out.println("=== Booting Task Management System ===");
        TaskManager manager = new TaskManager();

        System.out.println("Connecting to Database...");

        DBTest.loadEmployees(manager); 
        
        List<Task> allTasks = DBTest.loadTasks(manager, manager.getAllEmployeesList()); 
        
        int mainTasksCount = 0;
        int subTasksCount = 0;

        for (Task task : allTasks) {
            if (task.getTempParentId() == 0) {
                try {
                    manager.addTask(task, task.getCreator());
                    mainTasksCount++;
                } catch (Exception e) {
                    System.out.println("Warning: Skipped loading Task ID " + task.getTaskID() + " due to logic/permission error.");
                }
            }
        }
        
        for (Task subTask : allTasks) {
            if (subTask.getTempParentId() != 0) {
                Task parent = allTasks.stream()
                        .filter(t -> t.getTaskID() == subTask.getTempParentId())
                        .findFirst().orElse(null);
                        
                if (parent != null) {
                    try {
                        subTask.setParentTask(parent); 
                        manager.addSubTask(parent, subTask, subTask.getCreator());
                        subTasksCount++;
                    } catch (Exception e) {
                        System.out.println("Warning: Skipped loading SubTask ID " + subTask.getTaskID() + " due to logic/permission error.");
                    }
                }
            }
        }
        
        System.out.println("SUCCESS: Loaded " + mainTasksCount + " Main Tasks and " + subTasksCount + " Sub-Tasks from SQL!");
        System.out.println("System is ready for use!");
        
        System.out.println("Starting REST API Server on port 8080...");
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
            
            server.createContext("/api/hello", new HelloHandler());
            server.createContext("/api/employees", new EmployeesHandler(manager));
            server.createContext("/api/tasks", new TasksHandler(manager));
            
            server.setExecutor(null); 
            server.start();
            
            System.out.println("Server is running! Try opening http://localhost:8080/api/employees in your browser.");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static String readBody(HttpExchange exchange) throws IOException {
        return new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    }

    private static void send(HttpExchange exchange, int status, String body, String contentType) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType + "; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void sendText(HttpExchange exchange, int status, String body) throws IOException {
        send(exchange, status, body, "text/plain");
    }

    private static String errorMessage(Exception e) {
        return "Error from Java: " + (e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
    }

    static class HelloHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            sendText(exchange, 200, "Welcome to your awesome Task Management API!");
        }
    }

    static class EmployeesHandler implements HttpHandler {
        private TaskManager manager;

        public EmployeesHandler(TaskManager manager) {
            this.manager = manager;
        }

        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String method = exchange.getRequestMethod();

            if ("GET".equals(method)) {
                List<Map<String, Object>> employees = new ArrayList<>();
                for (Employee emp : manager.getAllEmployeesList()) {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", emp.getID_number());
                    item.put("full_name", emp.getFullName());
                    item.put("role", emp.getRole().getType().name());
                    employees.add(item);
                }
                send(exchange, 200, GSON.toJson(Map.of("employees", employees)), "application/json");

            } else if ("POST".equals(method)) {
                try {
                    String requestBody = readBody(exchange);
                    System.out.println(">>> Received JSON Employee: " + requestBody);
                    Employee newEmployee = GSON.fromJson(requestBody, Employee.class);
                    if (newEmployee == null || newEmployee.getRole() == null || newEmployee.getRole().getType() == null) {
                        throw new IllegalArgumentException("Employee must include a valid role.");
                    }
                    manager.addEmployee(newEmployee);
                    sendText(exchange, 201, "Java Server: Employee created and saved to DB successfully!");
                } catch (IllegalStateException e) {
                    // Duplicate ID
                    sendText(exchange, 409, errorMessage(e));
                } catch (Exception e) {
                    System.out.println(">>> Failed to create employee: " + e);
                    sendText(exchange, 400, errorMessage(e));
                }
            } else {
                sendText(exchange, 405, "Method not allowed. Use GET or POST.");
            }
        }
    }

    static class TasksHandler implements HttpHandler {
        private TaskManager manager;

        public TasksHandler(TaskManager manager) {
            this.manager = manager;
        }

        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String method = exchange.getRequestMethod();
            String path = exchange.getRequestURI().getPath();
            String rest = path.substring("/api/tasks".length());
            if (rest.startsWith("/")) {
                rest = rest.substring(1);
            }
            String[] parts = rest.isEmpty() ? new String[0] : rest.split("/");

            // Everything except "POST /api/tasks" is handled here:
            //   GET    /api/tasks
            //   GET    /api/tasks/{id}
            //   PATCH  /api/tasks/{id}/status     body: {"employee_id":1,"status":"Done"}
            //   PUT    /api/tasks/{id}/assignee   body: {"employee_id":1,"assignee_id":2}
            //   POST   /api/tasks/{id}/subtasks   body: a task JSON (creator = the acting employee)
            //   DELETE /api/tasks/{id}?employee_id=1
            if (parts.length > 0 || !"POST".equals(method)) {
                try {
                    handleTaskRoutes(exchange, method, parts);
                } catch (NotFoundException e) {
                    sendText(exchange, 404, errorMessage(e));
                } catch (UnauthorizedActionException e) {
                    sendText(exchange, 403, errorMessage(e));
                } catch (DependencyNotMetException e) {
                    sendText(exchange, 409, errorMessage(e));
                } catch (Exception e) {
                    System.out.println(">>> Task request failed: " + e);
                    sendText(exchange, 400, errorMessage(e));
                }
                return;
            }

            if ("POST".equals(method)) {
                try {
                    String requestBody = readBody(exchange);
                    System.out.println(">>> Received JSON Task: " + requestBody);
                    Task newTask = GSON.fromJson(requestBody, Task.class);
                    if (newTask == null || newTask.getCreator() == null || newTask.getAssignedEmployee() == null) {
                        throw new IllegalArgumentException("Task must include creator and assignedEmployee.");
                    }
                    Employee creator = manager.getEmployeeByID(newTask.getCreator().getID_number());
                    Employee assignee = manager.getEmployeeByID(newTask.getAssignedEmployee().getID_number());
                    if (creator == null || assignee == null) {
                        throw new IllegalArgumentException("Creator or Assignee ID does not exist in the system!");
                    }
                    newTask.setCreator(creator);
                    newTask.setAssignedEmployee(assignee);
                    manager.createTask(newTask, creator);
                    send(exchange, 201, GSON.toJson(Map.of("task_id", newTask.getTaskID(),
                            "message", "Java Server: Task created successfully!")), "application/json");
                } catch (UnauthorizedActionException e) {
                    sendText(exchange, 403, errorMessage(e));
                } catch (Exception e) {
                    System.out.println(">>> Failed to create task: " + e);
                    sendText(exchange, 400, errorMessage(e));
                }
            }
        }

        private void handleTaskRoutes(HttpExchange exchange, String method, String[] parts) throws IOException {
            if (parts.length == 0) {
                if (!"GET".equals(method)) {
                    sendText(exchange, 405, "Method not allowed on /api/tasks.");
                    return;
                }
                List<Map<String, Object>> tasks = new ArrayList<>();
                for (Task t : manager.getAllTasks()) {
                    tasks.add(taskToMap(t));
                }
                send(exchange, 200, GSON.toJson(Map.of("tasks", tasks)), "application/json");
                return;
            }

            int taskId = parseId(parts[0], "task id");
            Task task = manager.getTaskByID(taskId);
            if (task == null) {
                throw new NotFoundException("Task " + taskId + " does not exist.");
            }

            if (parts.length == 1) {
                if ("GET".equals(method)) {
                    send(exchange, 200, GSON.toJson(taskToMap(task)), "application/json");
                } else if ("DELETE".equals(method)) {
                    Employee actor = requireEmployee(queryInt(exchange, "employee_id"));
                    if (task.getParentTask() != null) {
                        throw new IllegalArgumentException("Deleting a sub-task is not supported.");
                    }
                    manager.DeleteTask(task, actor);
                    sendText(exchange, 200, "Java Server: Task deleted.");
                } else {
                    sendText(exchange, 405, "Method not allowed on /api/tasks/{id}.");
                }
                return;
            }

            if (parts.length == 2 && "status".equals(parts[1]) && "PATCH".equals(method)) {
                JsonObject body = readJson(exchange);
                Employee actor = requireEmployee(bodyInt(body, "employee_id"));
                String status = bodyString(body, "status");
                manager.updateTaskStatus(task, actor, status);
                sendText(exchange, 200, "Java Server: Status updated.");
            } else if (parts.length == 2 && "assignee".equals(parts[1]) && "PUT".equals(method)) {
                JsonObject body = readJson(exchange);
                Employee actor = requireEmployee(bodyInt(body, "employee_id"));
                Employee assignee = requireEmployee(bodyInt(body, "assignee_id"));
                manager.assignEmployeeToTask(task, assignee, actor);
                sendText(exchange, 200, "Java Server: Assignee updated.");
            } else if (parts.length == 2 && "subtasks".equals(parts[1]) && "POST".equals(method)) {
                Task subTask = GSON.fromJson(readBody(exchange), Task.class);
                if (subTask == null || subTask.getCreator() == null || subTask.getAssignedEmployee() == null) {
                    throw new IllegalArgumentException("Sub-task must include creator and assignedEmployee.");
                }
                Employee creator = requireEmployee(subTask.getCreator().getID_number());
                Employee assignee = requireEmployee(subTask.getAssignedEmployee().getID_number());
                subTask.setCreator(creator);
                subTask.setAssignedEmployee(assignee);
                manager.createSubTask(task, subTask, creator);
                send(exchange, 201, GSON.toJson(Map.of("task_id", subTask.getTaskID(),
                        "message", "Java Server: Sub-task created successfully!")), "application/json");
            } else {
                sendText(exchange, 405, "Unsupported route or method.");
            }
        }

        private Map<String, Object> taskToMap(Task t) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", t.getTaskID());
            item.put("task", t.getTask());
            item.put("status", t.getStatus());
            item.put("creator_id", t.getCreator().getID_number());
            item.put("assigned_employee_id", t.getAssignedEmployee().getID_number());
            item.put("parent_task_id", t.getParentTask() == null ? null : t.getParentTask().getTaskID());
            item.put("subtasks_count", t.getSubTasksQueue().size());
            return item;
        }

        private Employee requireEmployee(int id) {
            Employee e = manager.getEmployeeByID(id);
            if (e == null) {
                throw new IllegalArgumentException("Employee " + id + " does not exist in the system!");
            }
            return e;
        }

        private int parseId(String text, String what) {
            try {
                return Integer.parseInt(text);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Invalid " + what + ": " + text);
            }
        }

        private JsonObject readJson(HttpExchange exchange) throws IOException {
            JsonObject obj = GSON.fromJson(readBody(exchange), JsonObject.class);
            if (obj == null) {
                throw new IllegalArgumentException("Request body is empty.");
            }
            return obj;
        }

        private int bodyInt(JsonObject body, String field) {
            if (!body.has(field) || body.get(field).isJsonNull()) {
                throw new IllegalArgumentException("Missing field: " + field);
            }
            return body.get(field).getAsInt();
        }

        private String bodyString(JsonObject body, String field) {
            if (!body.has(field) || body.get(field).isJsonNull()) {
                throw new IllegalArgumentException("Missing field: " + field);
            }
            return body.get(field).getAsString();
        }

        private int queryInt(HttpExchange exchange, String name) {
            String query = exchange.getRequestURI().getQuery();
            if (query != null) {
                for (String pair : query.split("&")) {
                    String[] kv = pair.split("=", 2);
                    if (kv.length == 2 && kv[0].equals(name)) {
                        return parseId(kv[1], name);
                    }
                }
            }
            throw new IllegalArgumentException("Missing query parameter: " + name);
        }
    }

    static class NotFoundException extends RuntimeException {
        public NotFoundException(String message) {
            super(message);
        }
    }
}
