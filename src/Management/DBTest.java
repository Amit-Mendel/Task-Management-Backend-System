package Management;

import java.sql.ResultSet;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public class DBTest {
    
    // Connection settings come from environment variables (set in docker-compose.yml).
    private static final String HOST = envOrDefault("DB_HOST", "db");
    private static final String PASSWORD = requireEnv("DB_PASSWORD");
    private static final String URL = "jdbc:sqlserver://" + HOST + ":1433;databaseName=TaskDB;user=sa;password="
            + PASSWORD + ";encrypt=true;trustServerCertificate=true;";

    private static String envOrDefault(String name, String fallback) {
        String value = System.getenv(name);
        return (value == null || value.isBlank()) ? fallback : value;
    }

    private static String requireEnv(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Environment variable " + name + " is not set (see README).");
        }
        return value;
    }

    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(URL);
    }

    
    public static void saveEmployee(Employee emp) {
    	if (isEmployeeExists(emp.getID_number())) {
    		throw new IllegalStateException("Employee with ID " + emp.getID_number() + " already exists in SQL.");
        }
    	
    	String sql = "INSERT INTO employees (id_number, first_name, last_name, role, working_since) VALUES (?, ?, ?, ?, ?)";
    	try (Connection conn = getConnection();
                PreparedStatement pstmt = conn.prepareStatement(sql)) {
               
               String firstName = emp.getFirstName();
               String lastName = emp.getLastName();
               pstmt.setInt(1, emp.getID_number());
               pstmt.setString(2, firstName);
               pstmt.setString(3, lastName);
               pstmt.setString(4, emp.getRole().getType().name());
               pstmt.setInt(5, emp.getStartingDate());
               
               pstmt.executeUpdate();
               System.out.println("SUCCESS: Employee '" + firstName + "' was saved to SQL Server!");
    	} catch (SQLException e) {
    		throw new RuntimeException("Database error: " + e.getMessage());
        }
    }
    
    public static boolean isEmployeeExists(int id) {
        String sql = "SELECT COUNT(*) FROM employees WHERE id_number = ?"; 
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {            
            pstmt.setInt(1, id);
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) {
                int count = rs.getInt(1);
                return count > 0;
            }
            
        } catch (SQLException e) {
            throw new RuntimeException("Database error: " + e.getMessage());
        }
        return false;
    }
    
    public static boolean isTaskExists(String description, int creatorId) {
        String sql = "SELECT COUNT(*) FROM tasks WHERE task_description = ? AND creator_id = ?";
        
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
        	pstmt.setString(1, description);
            pstmt.setInt(2, creatorId);
            ResultSet rs = pstmt.executeQuery();
            
            if (rs.next()) {
                return rs.getInt(1) > 0;
            }
            
        } catch (SQLException e) {
            throw new RuntimeException("Database error: " + e.getMessage());
        }
        return false;
    }
    
    public static void saveTask(Task task) {
    	
    	if (isTaskExists(task.getTask(), task.getCreator().getID_number())) {
            throw new IllegalArgumentException("Task '" + task.getTask() + "' already exists for this creator.");
        }
    	
    	String sql = "INSERT INTO tasks (task_description, status, started, creator_id, assigned_employee_id, parent_task_id) VALUES (?, ?, ?, ?, ?, ?)";
            
    	try (Connection conn = getConnection();
                PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                
    			pstmt.setString(1, task.getTask());
                pstmt.setString(2, task.getStatus());
                pstmt.setInt(3, task.getStarted());
                pstmt.setInt(4, task.getCreator().getID_number());
                pstmt.setInt(5, task.getAssignedEmployee().getID_number());
                
                if (task.getParentTask() != null) {
                    pstmt.setInt(6, task.getParentTask().getTaskID());
                } else {
                    pstmt.setNull(6, Types.INTEGER);
                }
                pstmt.executeUpdate();       
                try (ResultSet generatedKeys = pstmt.getGeneratedKeys()) {
                    if (generatedKeys.next()) {
                        int realSqlId = generatedKeys.getInt(1);                        
                        task.setTaskID(realSqlId); 
                        
                        System.out.println("SUCCESS: Task '" + task.getTask() + "' was saved with SQL ID: " + realSqlId);
                    }
                }
                
            } catch (SQLException e) {
                throw new RuntimeException("Could not save task to SQL: " + e.getMessage());
            }
        }
    
    public static void updateTaskStatus(int taskId, String status) {
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement("UPDATE tasks SET status = ? WHERE task_id = ?")) {
            pstmt.setString(1, status);
            pstmt.setInt(2, taskId);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Could not update status in SQL: " + e.getMessage());
        }
    }

    public static void updateTaskAssignee(int taskId, int employeeId) {
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement("UPDATE tasks SET assigned_employee_id = ? WHERE task_id = ?")) {
            pstmt.setInt(1, employeeId);
            pstmt.setInt(2, taskId);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Could not update assignee in SQL: " + e.getMessage());
        }
    }

    // Sub-tasks are deleted first, because they point to their parent (foreign key).
    public static void deleteTask(Task task) {
        for (Node node = task.getSubTasksQueue().peek(); node != null; node = node.getNext()) {
            deleteTask(node.getTask());
        }
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement("DELETE FROM tasks WHERE task_id = ?")) {
            pstmt.setInt(1, task.getTaskID());
            pstmt.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Could not delete task from SQL: " + e.getMessage());
        }
    }

    public static List<Task> loadTasks(TaskManager manager, List<Employee> allEmployees) {
        List<Task> loadedTasks = new ArrayList<>();
        String sql = "SELECT * FROM tasks";
        
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            
            while (rs.next()) {
                int id = rs.getInt("task_id");
                String desc = rs.getString("task_description");
                String status = rs.getString("status");
                int started = rs.getInt("started");
                int creatorId = rs.getInt("creator_id");
                int assigneeId = rs.getInt("assigned_employee_id");
                
                Employee creator = findEmployeeById(allEmployees, creatorId);
                Employee assignee = findEmployeeById(allEmployees, assigneeId);
                
                int parentId = rs.getInt("parent_task_id");
                Task task = new Task(id, desc, status, started, creator, assignee);
                task.setTempParentId(parentId); 
                
                loadedTasks.add(task);
            }
        } catch (SQLException e) {
            System.out.println("ERROR: Could not load tasks from SQL: " + e.getMessage());
        }
        return loadedTasks;
    }

    private static Employee findEmployeeById(List<Employee> employees, int id) {
        return employees.stream().filter(e -> e.getID_number()== id).findFirst().orElse(null);
    }
    
    public static void loadEmployees(TaskManager manager) {
        String sql = "SELECT * FROM employees";
        
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            
            int count = 0;
            
            while (rs.next()) {
                int id = rs.getInt("id_number");
                String firstName = rs.getString("first_name");
                String lastName = rs.getString("last_name");
                String roleName = rs.getString("role");
                int workingSince = rs.getInt("working_since");
                
                Roles roleEnum = Roles.valueOf(roleName); 
                Role empRole = new Role(roleEnum, 0, roleName); 
                
                Employee emp = new Employee(firstName, lastName, id, workingSince, empRole);
                
                manager.loadEmployeeToMemory(emp);
                count++;
            }
            System.out.println("SUCCESS: Loaded " + count + " employees from SQL!");
            
        } catch (Exception e) {
            System.out.println("ERROR: Could not load employees from SQL.");
            e.printStackTrace();
        }
    }
    
    
    public static void main(String[] args) throws SQLException {
        try (Connection conn = getConnection()) {
            System.out.println("Connected to SQL Server successfully.");
        }
    }
}