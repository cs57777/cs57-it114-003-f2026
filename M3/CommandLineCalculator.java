package M3;

/*
Challenge 1: Command-Line Calculator
------------------------------------
- Accept two numbers and an operator as command-line arguments
- Supports addition (+) and subtraction (-)
- Allow integer and floating-point numbers
- Ensures correct decimal places in output based on input (e.g., 0.1 + 0.2 → 1 decimal place)
- Display an error for invalid inputs or unsupported operators
- Capture 5 variations of tests

UCID: cs57 12/14/26
Plan: Find the numbers and operator within an arugment. Decide how many decimal places the output will have 
based on operator and numbers' decimals. Compute the intended calculation and format it as required. 
Check for and display errors due to invalid inputs or operators.
*/

public class CommandLineCalculator extends BaseClass {
    private static String ucid = "cs57"; // <-- change to your ucid

    public static void main(String[] args) {
        printHeader(ucid, 1, "Objective: Implement a calculator using command-line arguments.");

        if (args.length != 3) {
            System.out.println("Usage: java M3.CommandLineCalculator <num1> <operator> <num2>");
            printFooter(ucid, 1);
            return;
        }

        try {
            System.out.println("Calculating result...");
            // extract the equation (format is <num1> <operator> <num2>)
            String num1 = args[0];
            String operator = args[1];
            String num2 = args[2];
    
            double n1 = Double.parseDouble(num1);
            double n2 = Double.parseDouble(num2);
            int decimal1;
            if (num1.contains(".")) {
                decimal1 = num1.length() - num1.indexOf(".") - 1;
            }
            else { decimal1 = 0;}
            
            int decimal2;
            if (num2.contains(".")) {
                decimal2 = num2.length() - num2.indexOf(".") - 1;
            }
            else { decimal2 = 0;}
            
            int decimals = Math.max(decimal1, decimal2);

            double answer;
            if (operator.equals("+")) {
                answer = n1 + n2;
                }
            else if (operator.equals("-")) {
                answer = n1 - n2;
            }
            else {
                throw new Exception(); //sends to catch
            }
            System.out.printf("%."+decimals+"f%n", answer);
            
            // generate the equation result (Important: ensure decimals display as the
            // longest decimal passed)
            // i.e., 0.1 + 0.2 would show as one decimal place (0.3), 0.11 + 0.2 would shows
            // as two (0.31), etc

        } catch (Exception e) {
            System.out.println("Invalid input. Please ensure correct format and valid numbers.");
        }

        printFooter(ucid, 1);
    }
}
