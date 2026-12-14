import java.sql.SQLException;

import dao.StaffDAO;
import dao.StudentDAO;

public class RegistrationTest {

    public static void main(String[] args) {

        StudentDAO studentDAO = new StudentDAO();
        StaffDAO staffDAO = new StaffDAO();

        try {

            // Register Student
            int studentId = studentDAO.registerStudent(
                "Rahul",
                "STU101",
                "CSE"
            );

            System.out.println("Student Registered Successfully!");
            System.out.println("Student ID: " + studentId);


            // Register Staff
            int staffId = staffDAO.registerStaff(
                "Amit",
                "EMP101",
                "Computer Science"
            );

            System.out.println("Staff Registered Successfully!");
            System.out.println("Staff ID: " + staffId);

        } catch (SQLException e) {

            System.out.println("Registration Failed!");
            e.printStackTrace();

        }
    }
}