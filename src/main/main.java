package Main;
import config.config;
import java.util.Scanner;
import java.util.Map;
import java.util.List;

public class main {
    // --- View Methods ---
    public static void viewApplicants() {
        String Query = "SELECT a_id, a_fname || ' ' || a_lname AS a_name, a_email, a_status FROM tbl_applicants";
        String[] headers = {"AID", "Name", "Email", "Status"};
        String[] columns = {"a_id", "a_name", "a_email", "a_status"};
        config conf = new config();
        conf.viewRecords(Query, headers, columns);
    }

    public static void viewRecruiters() {
        String Query = "SELECT u_id, u_name, u_email, u_type, u_status FROM tbl_user WHERE u_type IN ('Admin','Recruiter')";
        String[] headers = {"ID", "Name", "Email", "Type", "Status"};
        String[] columns = {"u_id", "u_name", "u_email", "u_type", "u_status"};
        config conf = new config();
        conf.viewRecords(Query, headers, columns);
    }

    public static void viewPositions() {
        String Query = "SELECT * FROM tbl_positions";
        String[] headers = {"Position ID", "Code", "Title", "Description"};
        String[] columns = {"pos_id", "pos_code", "pos_title", "pos_desc"};
        config conf = new config();
        conf.viewRecords(Query, headers, columns);
    }

    public static void viewApplicationsAll() {
        String Query = "SELECT AP.app_id, A.a_fname || ' ' || A.a_lname AS applicant, P.pos_title, AP.status, AP.score "
                     + "FROM tbl_applications AP "
                     + "JOIN tbl_applicants A ON AP.a_id = A.a_id "
                     + "JOIN tbl_positions P ON AP.pos_id = P.pos_id";
        String[] headers = {"AppID", "Applicant", "Position", "Status", "Score"};
        String[] columns = {"app_id", "applicant", "pos_title", "status", "score"};
        config conf = new config();
        conf.viewRecords(Query, headers, columns);
    }

    // --- Application Input / Interview Score Method ---
    public static void inputApplication(Scanner sc) {
        config con = new config();
        System.out.println("\n===== SUBMIT / UPDATE APPLICATION =====");

        // Applicant selection or creation
        int applicantId = 0;
        while (true) {
            System.out.println("\nExisting applicants:");
            viewApplicants();
            System.out.print("Enter Applicant ID (0 to register new applicant): ");
            if (sc.hasNextInt()) {
                applicantId = sc.nextInt();
                if (applicantId == 0) {
                    sc.nextLine();
                    System.out.print("First name: ");
                    String fname = sc.nextLine();
                    System.out.print("Last name: ");
                    String lname = sc.nextLine();
                    System.out.print("Email: ");
                    String email = sc.nextLine();
                    String sqlApplicant = "INSERT INTO tbl_applicants(a_fname, a_lname, a_email, a_status) VALUES (?, ?, ?, ?)";
                    con.addRecord(sqlApplicant, fname, lname, email, "Pending");
                    List<Map<String, Object>> newApp = con.fetchRecords("SELECT a_id FROM tbl_applicants WHERE a_email = ?", email);
                    if (!newApp.isEmpty()) applicantId = (Integer) newApp.get(0).get("a_id");
                    System.out.println("New applicant created with ID: " + applicantId);
                    break;
                } else {
                    List<Map<String, Object>> applicantCheck = con.fetchRecords("SELECT a_id FROM tbl_applicants WHERE a_id = ?", applicantId);
                    if (!applicantCheck.isEmpty()) break;
                    else System.out.println("Error: Applicant ID not found.");
                }
            } else {
                System.out.println("Invalid input. Please enter a number.");
                sc.next();
            }
        }

        // Choose position to apply
        viewPositions();
        int positionId = 0;
        while (true) {
            System.out.print("Enter Position ID to apply for: ");
            if (sc.hasNextInt()) {
                positionId = sc.nextInt();
                List<Map<String, Object>> posCheck = con.fetchRecords("SELECT pos_id FROM tbl_positions WHERE pos_id = ?", positionId);
                if (!posCheck.isEmpty()) break;
                else System.out.println("Error: Position ID not found.");
            } else {
                System.out.println("Invalid input. Please enter a number.");
                sc.next();
            }
        }

        sc.nextLine(); // consume newline
        System.out.print("Enter short resume/notes (single line): ");
        String resume = sc.nextLine();

        // Check existing application
        String checkQry = "SELECT * FROM tbl_applications WHERE a_id = ? AND pos_id = ?";
        List<Map<String, Object>> existingApp = con.fetchRecords(checkQry, applicantId, positionId);

        String sql;
        if (!existingApp.isEmpty()) {
            sql = "UPDATE tbl_applications SET resume = ?, status = ?, score = ? WHERE a_id = ? AND pos_id = ?";
            // Keep previous status if exists; default to 'Pending'
            String prevStatus = existingApp.get(0).get("status") != null ? existingApp.get(0).get("status").toString() : "Pending";
            Double prevScore = existingApp.get(0).get("score") != null ? Double.parseDouble(existingApp.get(0).get("score").toString()) : null;
            System.out.print("Enter application status (Pending/Interview/Hired/Rejected) [leave blank to keep '" + prevStatus + "']: ");
            String newStatus = sc.nextLine();
            if (newStatus.trim().isEmpty()) newStatus = prevStatus;
            Double score = prevScore;
            System.out.print("Enter interview score (numeric, leave blank to keep current): ");
            String scoreInput = sc.nextLine();
            if (!scoreInput.trim().isEmpty()) {
                try { score = Double.parseDouble(scoreInput); } catch (NumberFormatException e) { score = prevScore; }
            }
            con.updateRecord(sql, resume, newStatus, score, applicantId, positionId);
            System.out.println("SUCCESS: Application updated for Applicant ID " + applicantId + " to Position ID " + positionId + ".");
        } else {
            sql = "INSERT INTO tbl_applications(a_id, pos_id, resume, status, score) VALUES (?, ?, ?, ?, ?)";
            con.addRecord(sql, applicantId, positionId, resume, "Pending", null);
            System.out.println("SUCCESS: New application submitted for Applicant ID " + applicantId + " to Position ID " + positionId + ".");
        }
    }

    // --- Admin Approval Methods ---
    public static void approveRecruiters(Scanner sc) {
        config con = new config();
        System.out.println("\n===== APPROVE PENDING RECRUITERS =====");
        String pendingQry = "SELECT u_id, u_name, u_email, u_type, u_status FROM tbl_user WHERE u_type IN ('Admin','Recruiter') AND u_status = 'Pending'";
        List<Map<String, Object>> pendingUsers = con.fetchRecords(pendingQry);
        if (pendingUsers.isEmpty()) {
            System.out.println("No pending Recruiter/Admin users to approve.");
            return;
        }
        System.out.printf("%-5s %-20s %-30s %-10s %-10s\n", "ID", "Name", "Email", "Type", "Status");
        System.out.println("-------------------------------------------------------------------------");
        for (Map<String, Object> record : pendingUsers) {
            System.out.printf("%-5s %-20s %-30s %-10s %-10s\n",
                    record.get("u_id"),
                    record.get("u_name"),
                    record.get("u_email"),
                    record.get("u_type"),
                    record.get("u_status"));
        }
        System.out.print("\nEnter the ID of the user to APPROVE (or 0 to cancel): ");
        if (sc.hasNextInt()) {
            int userIdToApprove = sc.nextInt();
            if (userIdToApprove == 0) return;
            boolean found = pendingUsers.stream().anyMatch(user -> user.get("u_id").toString().equals(String.valueOf(userIdToApprove)));
            if (found) {
                String updateQry = "UPDATE tbl_user SET u_status = 'Approved' WHERE u_id = ? AND u_status = 'Pending'";
                con.updateRecord(updateQry, userIdToApprove);
                System.out.println("SUCCESS: User ID " + userIdToApprove + " has been APPROVED.");
            } else {
                System.out.println("Error: User ID " + userIdToApprove + " not found in the pending list or already approved.");
            }
        } else {
            System.out.println("Invalid input. Approval cancelled.");
            sc.next();
        }
    }

    public static void approveApplicants(Scanner sc) {
        config con = new config();
        System.out.println("\n===== APPROVE PENDING APPLICANTS =====");
        String pendingQry = "SELECT a_id, a_fname || ' ' || a_lname AS a_name, a_email, a_status FROM tbl_applicants WHERE a_status = 'Pending'";
        List<Map<String, Object>> pendingApplicants = con.fetchRecords(pendingQry);
        if (pendingApplicants.isEmpty()) {
            System.out.println("No pending applicants to approve.");
            return;
        }
        System.out.printf("%-5s %-20s %-30s %-10s\n", "ID", "Name", "Email", "Status");
        System.out.println("---------------------------------------------------------------");
        for (Map<String, Object> record : pendingApplicants) {
            System.out.printf("%-5s %-20s %-30s %-10s\n",
                    record.get("a_id"),
                    record.get("a_name"),
                    record.get("a_email"),
                    record.get("a_status"));
        }
        System.out.print("\nEnter the ID of the applicant to APPROVE (or 0 to cancel): ");
        if (sc.hasNextInt()) {
            int applicantIdToApprove = sc.nextInt();
            if (applicantIdToApprove == 0) return;
            boolean found = pendingApplicants.stream().anyMatch(app -> app.get("a_id").toString().equals(String.valueOf(applicantIdToApprove)));
            if (found) {
                String updateQry = "UPDATE tbl_applicants SET a_status = 'Approved' WHERE a_id = ? AND a_status = 'Pending'";
                con.updateRecord(updateQry, applicantIdToApprove);
                System.out.println("SUCCESS: Applicant ID " + applicantIdToApprove + " has been APPROVED.");
            } else {
                System.out.println("Error: Applicant ID " + applicantIdToApprove + " not found in the pending list or already approved.");
            }
        } else {
            System.out.println("Invalid input. Approval cancelled.");
            sc.next();
        }
    }

    // --- Update Methods ---
    public static void updateApplicant(Scanner sc) {
        config con = new config();
        System.out.println("\n===== UPDATE APPLICANT =====");
        viewApplicants();
        System.out.print("Enter Applicant ID to update (or 0 to cancel): ");
        if (!sc.hasNextInt()) {
            System.out.println("Invalid input. Update cancelled.");
            sc.next();
            return;
        }
        int applicantId = sc.nextInt();
        if (applicantId == 0) return;
        List<Map<String, Object>> applicantCheck = con.fetchRecords("SELECT * FROM tbl_applicants WHERE a_id = ?", applicantId);
        if (applicantCheck.isEmpty()) {
            System.out.println("Error: Applicant ID not found.");
            return;
        }
        Map<String, Object> currentApplicant = applicantCheck.get(0);
        sc.nextLine(); // consume newline
        System.out.println("--- Current Details: " + currentApplicant.get("a_fname") + " " + currentApplicant.get("a_lname") + " (" + currentApplicant.get("a_email") + ")");
        System.out.print("Enter new First Name (leave blank to keep '" + currentApplicant.get("a_fname") + "'): ");
        String newFname = sc.nextLine();
        if (newFname.trim().isEmpty()) newFname = currentApplicant.get("a_fname").toString();
        System.out.print("Enter new Last Name (leave blank to keep '" + currentApplicant.get("a_lname") + "'): ");
        String newLname = sc.nextLine();
        if (newLname.trim().isEmpty()) newLname = currentApplicant.get("a_lname").toString();
        System.out.print("Enter new Email (leave blank to keep '" + currentApplicant.get("a_email") + "'): ");
        String newEmail = sc.nextLine();
        if (newEmail.trim().isEmpty()) newEmail = currentApplicant.get("a_email").toString();
        System.out.print("Enter new Password (leave blank to keep old password): ");
        String newPass = sc.nextLine();
        if (newPass.trim().isEmpty()) newPass = currentApplicant.get("a_pass") != null ? currentApplicant.get("a_pass").toString() : "";
        System.out.print("Enter new Status ('Pending', 'Approved', 'Active', 'Inactive', leave blank to keep '" + currentApplicant.get("a_status") + "'): ");
        String newStatus = sc.nextLine();
        if (newStatus.trim().isEmpty()) newStatus = currentApplicant.get("a_status").toString();
        String updateQry = "UPDATE tbl_applicants SET a_fname = ?, a_lname = ?, a_email = ?, a_pass = ?, a_status = ? WHERE a_id = ?";
        con.updateRecord(updateQry, newFname, newLname, newEmail, newPass, newStatus, applicantId);
        System.out.println("SUCCESS: Applicant ID " + applicantId + " has been UPDATED.");
    }

    public static void updatePosition(Scanner sc) {
        config con = new config();
        System.out.println("\n===== UPDATE POSITION =====");
        viewPositions();
        System.out.print("Enter Position ID to update (or 0 to cancel): ");
        if (!sc.hasNextInt()) {
            System.out.println("Invalid input. Update cancelled.");
            sc.next();
            return;
        }
        int positionId = sc.nextInt();
        if (positionId == 0) return;
        List<Map<String, Object>> posCheck = con.fetchRecords("SELECT * FROM tbl_positions WHERE pos_id = ?", positionId);
        if (posCheck.isEmpty()) {
            System.out.println("Error: Position ID not found.");
            return;
        }
        Map<String, Object> currentPos = posCheck.get(0);
        sc.nextLine(); // consume newline
        System.out.println("--- Current Details: " + currentPos.get("pos_code") + " - " + currentPos.get("pos_title"));
        System.out.print("Enter new Position Code (leave blank to keep '" + currentPos.get("pos_code") + "'): ");
        String newCode = sc.nextLine();
        if (newCode.trim().isEmpty()) newCode = currentPos.get("pos_code").toString();
        System.out.print("Enter new Position Title (leave blank to keep '" + currentPos.get("pos_title") + "'): ");
        String newTitle = sc.nextLine();
        if (newTitle.trim().isEmpty()) newTitle = currentPos.get("pos_title").toString();
        System.out.print("Enter new Description (leave blank to keep current): ");
        String newDesc = sc.nextLine();
        if (newDesc.trim().isEmpty()) newDesc = currentPos.get("pos_desc") != null ? currentPos.get("pos_desc").toString() : "";
        String updateQry = "UPDATE tbl_positions SET pos_code = ?, pos_title = ?, pos_desc = ? WHERE pos_id = ?";
        con.updateRecord(updateQry, newCode, newTitle, newDesc, positionId);
        System.out.println("SUCCESS: Position ID " + positionId + " has been UPDATED.");
    }

    public static void updateUser(Scanner sc) {
        config con = new config();
        System.out.println("\n===== UPDATE USER ACCOUNT (Admin/Recruiter) =====");
        viewRecruiters();
        System.out.print("Enter User ID to update (or 0 to cancel): ");
        if (!sc.hasNextInt()) {
            System.out.println("Invalid input. Update cancelled.");
            sc.next();
            return;
        }
        int userId = sc.nextInt();
        if (userId == 0) return;
        List<Map<String, Object>> userCheck = con.fetchRecords("SELECT * FROM tbl_user WHERE u_id = ?", userId);
        if (userCheck.isEmpty()) {
            System.out.println("Error: User ID not found in tbl_user.");
            return;
        }
        Map<String, Object> currentUser = userCheck.get(0);
        sc.nextLine(); // consume newline
        System.out.println("--- Current Details: " + currentUser.get("u_name") + " (" + currentUser.get("u_email") + ", " + currentUser.get("u_type") + ")");
        System.out.print("Enter new Full Name (leave blank to keep '" + currentUser.get("u_name") + "'): ");
        String newName = sc.nextLine();
        if (newName.trim().isEmpty()) newName = currentUser.get("u_name").toString();
        System.out.print("Enter new Email (leave blank to keep '" + currentUser.get("u_email") + "'): ");
        String newEmail = sc.nextLine();
        if (newEmail.trim().isEmpty()) newEmail = currentUser.get("u_email").toString();
        System.out.print("Enter new Type ('Admin', 'Recruiter', leave blank to keep '" + currentUser.get("u_type") + "'): ");
        String newType = sc.nextLine();
        if (newType.trim().isEmpty()) newType = currentUser.get("u_type").toString();
        System.out.print("Enter new Password (leave blank to keep old password): ");
        String newPass = sc.nextLine();
        if (newPass.trim().isEmpty()) newPass = currentUser.get("u_pass") != null ? currentUser.get("u_pass").toString() : "";
        System.out.print("Enter new Status ('Pending', 'Approved', 'Inactive', leave blank to keep '" + currentUser.get("u_status") + "'): ");
        String newStatus = sc.nextLine();
        if (newStatus.trim().isEmpty()) newStatus = currentUser.get("u_status").toString();
        String updateQry = "UPDATE tbl_user SET u_name = ?, u_email = ?, u_type = ?, u_status = ?, u_pass = ? WHERE u_id = ?";
        con.updateRecord(updateQry, newName, newEmail, newType, newStatus, newPass, userId);
        System.out.println("SUCCESS: User ID " + userId + " has been UPDATED.");
    }

    // --- Delete Methods (user/applicant/position) ---
    public static void deleteRecord(Scanner sc, String type) {
        config con = new config();
        String idColumn, table, nameColumn, typeName = "";
        switch(type) {
            case "user":
                idColumn = "u_id";
                table = "tbl_user";
                nameColumn = "u_name";
                typeName = "User (Admin/Recruiter)";
                viewRecruiters();
                break;
            case "applicant":
                idColumn = "a_id";
                table = "tbl_applicants";
                nameColumn = "a_fname || ' ' || a_lname";
                typeName = "Applicant";
                viewApplicants();
                break;
            case "position":
                idColumn = "pos_id";
                table = "tbl_positions";
                nameColumn = "pos_title";
                typeName = "Position";
                viewPositions();
                break;
            default:
                System.out.println("Invalid record type for deletion.");
                return;
        }
        System.out.println("\n===== DELETE " + typeName.toUpperCase() + " =====");
        System.out.print("Enter " + typeName + " ID to DELETE (or 0 to cancel): ");
        if (!sc.hasNextInt()) {
            System.out.println("Invalid input. Deletion cancelled.");
            sc.next();
            return;
        }
        int idToDelete = sc.nextInt();
        if (idToDelete == 0) return;
        String checkQry = "SELECT " + nameColumn + " AS name FROM " + table + " WHERE " + idColumn + " = ?";
        List<Map<String, Object>> recordCheck = con.fetchRecords(checkQry, idToDelete);
        if (recordCheck.isEmpty()) {
            System.out.println("Error: " + typeName + " ID " + idToDelete + " not found.");
            return;
        }
        String name = recordCheck.get(0).get("name").toString();
        System.out.print("Are you sure you want to DELETE " + typeName + " '" + name + "' (ID: " + idToDelete + ")? (Y/N): ");
        char confirm = sc.next().charAt(0);
        if (confirm == 'Y' || confirm == 'y') {
            // If deleting applicant or position, remove associated applications first
            if (type.equals("applicant") || type.equals("position")) {
                String deleteAppsQry = (type.equals("applicant"))
                    ? "DELETE FROM tbl_applications WHERE a_id = ?"
                    : "DELETE FROM tbl_applications WHERE pos_id = ?";
                con.deleteRecord(deleteAppsQry, idToDelete);
                System.out.println("INFO: Associated applications have been deleted.");
            }
            String deleteQry = "DELETE FROM " + table + " WHERE " + idColumn + " = ?";
            con.deleteRecord(deleteQry, idToDelete);
            System.out.println("SUCCESS: " + typeName + " ID " + idToDelete + " (" + name + ") has been DELETED.");
        } else {
            System.out.println("Deletion cancelled.");
        }
    }

    // --- Dashboards ---
    public static void adminDashboard(Scanner sc) {
        int adminChoice;
        char adminCont;
        do {
            System.out.println("\n===== ADMIN DASHBOARD =====");
            System.out.println("1. View All Recruiter Accounts");
            System.out.println("2. Approve Pending Recruiters/Admins");
            System.out.println("3. Approve Pending Applicants");
            System.out.println("--- Management ---");
            System.out.println("4. Update User Account (Admin/Recruiter)");
            System.out.println("5. Delete User Account (Admin/Recruiter)");
            System.out.println("6. Update Applicant Account");
            System.out.println("7. Delete Applicant Account");
            System.out.println("8. View All Positions");
            System.out.println("9. Update Position");
            System.out.println("10. Delete Position");
            System.out.println("11. View All Applications");
            System.out.println("12. Back to Main Menu");
            System.out.print("Enter choice: ");
            if (sc.hasNextInt()) {
                adminChoice = sc.nextInt();
            } else {
                System.out.println("Invalid input. Please enter a number.");
                sc.next();
                adminChoice = 0;
            }
            switch (adminChoice) {
                case 1:
                    System.out.println("\n--- All Recruiter/Admin Accounts ---");
                    viewRecruiters();
                    break;
                case 2:
                    approveRecruiters(sc);
                    break;
                case 3:
                    approveApplicants(sc);
                    break;
                case 4:
                    updateUser(sc);
                    break;
                case 5:
                    deleteRecord(sc, "user");
                    break;
                case 6:
                    updateApplicant(sc);
                    break;
                case 7:
                    deleteRecord(sc, "applicant");
                    break;
                case 8:
                    viewPositions();
                    break;
                case 9:
                    updatePosition(sc);
                    break;
                case 10:
                    deleteRecord(sc, "position");
                    break;
                case 11:
                    System.out.println("\n--- All Applications ---");
                    viewApplicationsAll();
                    break;
                case 12:
                    return;
                default:
                    System.out.println("Invalid choice.");
            }
            System.out.print("Do you want to continue in the Admin Dashboard? (Y/N): ");
            if (sc.hasNext()) {
                adminCont = sc.next().charAt(0);
            } else {
                adminCont = 'N';
            }
        } while (adminCont == 'Y' || adminCont == 'y');
    }

    public static void recruiterDashboard(Scanner sc) {
        config con = new config();
        int recruiterChoice;
        char recruiterCont;
        do {
            System.out.println("\n===== RECRUITER DASHBOARD =====");
            System.out.println("1. View All Positions");
            System.out.println("2. View All Applications");
            System.out.println("3. Input / Update Application (score/status)");
            System.out.println("4. Back to Main Menu");
            System.out.print("Enter choice: ");
            if (sc.hasNextInt()) {
                recruiterChoice = sc.nextInt();
            } else {
                System.out.println("Invalid input. Please enter a number.");
                sc.next();
                recruiterChoice = 0;
            }
            switch (recruiterChoice) {
                case 1:
                    viewPositions();
                    break;
                case 2:
                    viewApplicationsAll();
                    break;
                case 3:
                    inputApplication(sc);
                    break;
                case 4:
                    return;
                default:
                    System.out.println("Invalid choice.");
            }
            System.out.print("Do you want to continue in the Recruiter Dashboard? (Y/N): ");
            if (sc.hasNext()) {
                recruiterCont = sc.next().charAt(0);
            } else {
                recruiterCont = 'N';
            }
        } while (recruiterCont == 'Y' || recruiterCont == 'y');
    }

    public static void applicantDashboard(Scanner sc, int applicantId) {
        config con = new config();
        int applicantChoice;
        char applicantCont;
        do {
            System.out.println("\n===== APPLICANT DASHBOARD =====");
            System.out.println("Welcome Applicant ID: " + applicantId);
            System.out.println("1. View My Applications");
            System.out.println("2. Submit / Update Application");
            System.out.println("3. Back to Main Menu");
            System.out.print("Enter choice: ");
            if (sc.hasNextInt()) {
                applicantChoice = sc.nextInt();
            } else {
                System.out.println("Invalid input. Please enter a number.");
                sc.next();
                applicantChoice = 0;
            }
            switch (applicantChoice) {
                case 1:
                    String Query = "SELECT P.pos_title, AP.status, AP.score, AP.resume "
                            + "FROM tbl_applications AP "
                            + "JOIN tbl_positions P ON AP.pos_id = P.pos_id "
                            + "WHERE AP.a_id = ?";
                    List<Map<String, Object>> apps = con.fetchRecords(Query, applicantId);
                    if (apps != null && !apps.isEmpty()) {
                        System.out.printf("%-30s %-15s %-10s %-30s\n", "Position", "Status", "Score", "Resume");
                        System.out.println("--------------------------------------------------------------------------");
                        for (Map<String, Object> record : apps) {
                            System.out.printf("%-30s %-15s %-10s %-30s\n",
                                    record.get("pos_title"),
                                    record.get("status"),
                                    record.get("score"),
                                    record.get("resume"));
                        }
                    } else {
                        System.out.println("No applications found for this applicant.");
                    }
                    break;
                case 2:
                    inputApplication(sc);
                    break;
                case 3:
                    return;
                default:
                    System.out.println("Invalid choice.");
            }
            System.out.print("Do you want to continue in the Applicant Dashboard? (Y/N): ");
            if (sc.hasNext()) {
                applicantCont = sc.next().charAt(0);
            } else {
                applicantCont = 'N';
            }
        } while (applicantCont == 'Y' || applicantCont == 'y');
    }

    // --- Main Method ---
    public static void main(String[] args) {
        config con = new config();
        con.connectDB();
        int choice;
        char cont;
        Scanner sc = new Scanner(System.in);
        do {
            System.out.println("===== MAIN MENU =====");
            System.out.println("1. Login");
            System.out.println("2. Register");
            System.out.println("3. Exit");
            System.out.print("Enter choice: ");
            if (sc.hasNextInt()) {
                choice = sc.nextInt();
            } else {
                System.out.println("Invalid input. Please enter a number.");
                sc.next();
                choice = 0;
            }
            switch (choice) {
                case 1:
                    System.out.print("Enter email: ");
                    String em = sc.next();
                    System.out.print("Enter Password: ");
                    String pas = sc.next();
                    while (true) {
                        String userQry = "SELECT * FROM tbl_user WHERE u_email = ? AND u_pass = ?";
                        List<Map<String, Object>> userResult = con.fetchRecords(userQry, em, pas);
                        String applicantQry = "SELECT * FROM tbl_applicants WHERE a_email = ? AND a_pass = ?";
                        List<Map<String, Object>> applicantResult = con.fetchRecords(applicantQry, em, pas);
                        if (!userResult.isEmpty()) {
                            Map<String, Object> user = userResult.get(0);
                            String stat = user.get("u_status").toString();
                            String type = user.get("u_type").toString();
                            if (stat.equals("Pending")) {
                                System.out.println("Account is Pending, Contact the Admin!");
                                break;
                            } else {
                                System.out.println("LOGIN SUCCESS!");
                                if (type.equals("Admin")) {
                                    adminDashboard(sc);
                                } else if (type.equals("Recruiter")) {
                                    recruiterDashboard(sc);
                                }
                                break;
                            }
                        } else if (!applicantResult.isEmpty()) {
                            Map<String, Object> applicant = applicantResult.get(0);
                            String stat = applicant.get("a_status").toString();
                            if (stat.equals("Approved") || stat.equals("Active")) {
                                System.out.println("LOGIN SUCCESS!");
                                int applicantId = (Integer) applicant.get("a_id");
                                applicantDashboard(sc, applicantId);
                                break;
                            } else {
                                System.out.println("Applicant account status is " + stat + ". Contact administration.");
                                break;
                            }
                        } else {
                            System.out.println("INVALID CREDENTIALS");
                            break;
                        }
                    }
                    break;
                case 2:
                    System.out.print("Enter first name: ");
                    String fname = sc.next();
                    System.out.print("Enter last name: ");
                    String lname = sc.next();
                    System.out.print("Enter email: ");
                    String email = sc.next();
                    System.out.print("Register as (1 - Admin/2 -Recruiter/3 - Applicant): ");
                    int t;
                    if (sc.hasNextInt()) {
                        t = sc.nextInt();
                    } else {
                        System.out.println("Invalid input. Assuming Applicant (3).");
                        sc.next();
                        t = 3;
                    }
                    while (t > 3 || t < 1) {
                        System.out.print("Invalid, choose between 1, 2, & 3 only: ");
                        if (sc.hasNextInt()) {
                            t = sc.nextInt();
                        } else {
                            System.out.println("Invalid input. Assuming Applicant (3).");
                            sc.next();
                            t = 3;
                        }
                    }
                    String tp = "";
                    if (t == 1) tp = "Admin";
                    else if (t == 2) tp = "Recruiter";
                    else tp = "Applicant";
                    System.out.print("Enter Password: ");
                    String pass = sc.next();
                    if (tp.equals("Applicant")) {
                        String sqlApplicant = "INSERT INTO tbl_applicants(a_fname, a_lname, a_email, a_pass, a_status) VALUES (?, ?, ?, ?, ?)";
                        con.addRecord(sqlApplicant, fname, lname, email, pass, "Pending");
                        System.out.println("Registration successful. Status is 'Pending' for admin approval.");
                    } else {
                        String name = fname + " " + lname;
                        String sqlUser = "INSERT INTO tbl_user(u_name, u_email, u_type, u_status, u_pass) VALUES (?, ?, ?, ?, ?)";
                            con.addRecord(sqlUser, name, email, tp, "Pending", pass);
                        System.out.println("Registration successful. Status is 'Pending' for admin approval.");
                    }
                    break;
                case 3:
                    System.exit(0);
                    break;
                default:
                    System.out.println("Invalid choice.");
            }
            System.out.print("Do you want to continue? (Y/N): ");
            if (sc.hasNext()) {
                cont = sc.next().charAt(0);
            } else {
                cont = 'N';
            }
        } while (cont == 'Y' || cont == 'y');
        System.out.println("Thank you! Program ended.");
    }
}
