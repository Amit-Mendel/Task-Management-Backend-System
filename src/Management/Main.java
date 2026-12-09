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
                    sendText(exchange, 201, "Java Server: Task created successfully!");
                } catch (Exception e) {
                    System.out.println(">>> Failed to create task: " + e);
                    sendText(exchange, 400, errorMessage(e));
                }
            } else {
                sendText(exchange, 405, "GET Tasks is not supported yet.");
            }
        }
    }
}
