package Management;
import java.util.TreeMap;
import java.util.ArrayList;

public class TaskManager {
	Permissions permission;
	private TreeMap<Integer, Employee> employeesTree;
	private ArrayList<Task> list;
	
	public TaskManager() {
		this.permission = new Permissions();
		this.employeesTree = new TreeMap<>();
		this.list = new ArrayList<>();
	}

	public void updateTaskStatus(Task task, Employee employee, String status) {
		if(permission.updateTaskStatus(task, employee)) {
			if(status.equals("Done")) {
				for (Node node = task.getSubTasksQueue().peek(); node != null; node = node.getNext()) {
					Task subTask = node.getTask();
					if(!subTask.getStatus().equals("Done")) {
						throw new DependencyNotMetException("Cannot complete task: Subtask " + subTask.getTaskID() + " is not Done yet.");
					}
				}
			}
		DBTest.updateTaskStatus(task.getTaskID(), status);
		task.setStatus(status);
		System.out.println("Task " + task.getTaskID() + " :Status updated");
		} else {
			throw new UnauthorizedActionException("You dont have permission to do this action.");
		}
	}
	
	public void assignEmployeeToTask(Task task, Employee assignee, Employee actor) {
		if(permission.Can_assignEmployeeToTask(task, actor)) {
			DBTest.updateTaskAssignee(task.getTaskID(), assignee.getID_number());
			task.setAssignedEmployee(assignee);
			System.out.println(assignee + " was assigned to task " + task.getTaskID());
		}
		else {
			throw new UnauthorizedActionException("You dont have permission to do this action.");
		}
	}
	
	public void DeleteTask(Task task, Employee employee) {
		if(permission.Can_delete_task(employee, task)) {
			System.out.println("Task " + task.getTaskID() + " Deleted by " + employee.getFullName());
			DBTest.deleteTask(task);
			list.remove(task);
		}
		else {
			throw new UnauthorizedActionException("You dont have permission to do this action.");
		}
	}
	
	public void addTask(Task task, Employee employee) {
		if(permission.Can_add_task(employee, task)) {
			list.add(task);
			System.out.println(employee +" created task " + task.getTaskID());
		}
		else {
			throw new UnauthorizedActionException("You dont have permission to do this action.");
		}
	}
	
	// Used by the API: checks permission first, and only then saves to SQL and memory.
	public void createTask(Task task, Employee employee) {
		if(!permission.Can_add_task(employee, task)) {
			throw new UnauthorizedActionException("You dont have permission to do this action.");
		}
		DBTest.saveTask(task);
		list.add(task);
		System.out.println(employee + " created task " + task.getTaskID());
	}
	
	// Used by the API: checks permission first, then saves the sub-task to SQL (with its parent) and attaches it.
	public void createSubTask(Task parent, Task subTask, Employee employee) {
		if(!permission.Can_addSubTask(parent, employee)) {
			throw new UnauthorizedActionException("You dont have permission to do this action.");
		}
		subTask.setParentTask(parent);
		DBTest.saveTask(subTask);
		parent.addSubTask(subTask, employee);
		System.out.println("SubTask " + subTask.getTaskID() + " added to " + parent.getTaskID());
	}

	public ArrayList<Task> getAllTasks() {
		return new ArrayList<>(list);
	}

	// Finds a task (main task or sub-task) by its ID. Returns null if not found.
	public Task getTaskByID(int id) {
		for (Task t : list) {
			Task found = findInTree(t, id);
			if (found != null) {
				return found;
			}
		}
		return null;
	}

	private Task findInTree(Task task, int id) {
		if (task.getTaskID() == id) {
			return task;
		}
		for (Node node = task.getSubTasksQueue().peek(); node != null; node = node.getNext()) {
			Task found = findInTree(node.getTask(), id);
			if (found != null) {
				return found;
			}
		}
		return null;
	}

	public void employeeTasks(Employee employee) {
		if(permission.getEmployeeTasks(employee)) {
			boolean found = false;
			for (Task t : list) {
				if(t.getAssignedEmployee().getID_number() == employee.getID_number()) {
					System.out.println("Task: " + t.getTaskID());
					found = true;
				}
			}
			if(!found) {
				System.out.println("No tasks found for " + employee);
			}
		}
	}
	
	public void addSubTask(Task task, Task subTask, Employee employee) {
		if(permission.Can_addSubTask(task, employee)) {
			task.addSubTask(subTask, employee);
			System.out.println("SubTask add to " + task.getTaskID());
		} else {
			throw new UnauthorizedActionException("You dont have permission to do this action.");
		}
	}
	
	public void addEmployee(Employee employee) {
		DBTest.saveEmployee(employee);
		this.employeesTree.put(employee.getID_number(), employee);
		System.out.println("Employee added");
	}
	
	public void loadEmployeeToMemory(Employee employee) {
	    employeesTree.put(employee.getID_number(), employee);
	}
	
	public Employee getEmployeeByID(int id) {
		Employee foundEmployee = employeesTree.get(id);
		
		if(foundEmployee == null) {
			System.out.println("Employee with id: " + id + " not Found.");
		}
		return foundEmployee;
	}
	
	public ArrayList<Employee> getAllEmployeesList() {
		return new ArrayList<>(this.employeesTree.values());
	}
	
}
