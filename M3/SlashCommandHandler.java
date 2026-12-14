package M3;

/*
Challenge 2: Simple Slash Command Handler
-----------------------------------------
- Accept user input as slash commands
  - "/greet <name>" → Prints "Hello, <name>!"
  - "/roll <num>d<sides>" → Roll <num> dice with <sides> and returns a single outcome as "Rolled <num>d<sides> and got <result>!"
  - "/echo <message>" → Prints the message back
  - "/quit" → Exits the program
- Commands are case-insensitive
- Print an error for unrecognized commands
- Print errors for invalid command formats (when applicable)
- Capture 3 variations of each command except "/quit"

UCID: cs57 12/14/26
Plan: Take input and read what command and directions were passed through. Use formatting (/) to identify commands from other user input text. 
Create a large if, else if loop for commands. For greet, print inputted string. For roll, use a random number generator and use inputed numbers.
For echo, print inputted string. For quit, break the loop.
Identify and print errors for invalid commands and formatting.
*/

import java.util.Scanner;

public class SlashCommandHandler extends BaseClass {
    private static String ucid = "cs57"; // <-- change to your UCID

    public static void main(String[] args) {
        printHeader(ucid, 2, "Objective: Implement a simple slash command parser.");

        Scanner scanner = new Scanner(System.in);

        // Can define any variables needed here

        while (true) {
            System.out.print("Enter command: ");
            // get entered text
            String input = scanner.nextLine().trim();
            String[] parts = input.split("\\s+", 2);
            String command = parts[0].toLowerCase();
            String argument ;
            if (parts.length > 1) { argument = parts[1]; }
            else { argument = ""; }

            // check if greet 
            if (command.equals("/greet")) {
                if (argument.isEmpty()) {
                    System.out.println("Error. No name entered.");
                }
                else {
                    System.out.println("Hello, "+ argument + "!");
                }
            }
            else if (command.equals("/roll")) {
                argument = argument.toLowerCase();
                if (argument.matches("[0-9]+d[0-9]+")) {
                    try {
                        String[] dice = argument.split("d");
                        int num = Integer.parseInt(dice[0]);
                        int sides =  Integer.parseInt(dice[1]);
                        long result = 0;

                        if (num <=0 || sides <=0) {
                            System.out.println("Error. Check dice values.");
                        }
                        else {
                            for (int i=0; i<num; i++) {
                                result += (int)(Math.random() * sides) + 1;
                            }
                            System.out.println("Rolled " + argument + " and got " + result + "!");
                        }
                    }
                   catch (NumberFormatException e) {
                    System.out.println("Error. Check numbers.");
                   }
                }
                else {
                    System.out.println("Error. Check dice format.");
                }
            }
            else if (command.equals("/echo")) {
                if (argument.isEmpty()) {
                    System.out.println("Error. No message.");
                }
                else {
                    System.out.println(argument);
                }
            }
            else if (command.equals("/quit")) {
                 if (argument.isEmpty()) {
                    break;
                }
                else {
                    System.out.println("Error. No arguments allowed.");
                }
            }
            else {
                System.out.println("Error. Command not recognized.");
            }
            

            //// process greet

            // check if roll
            //// process roll
            //// handle invalid formats



            // check if echo
            //// process echo

            // check if quit
            //// process quit

            // handle invalid commnads

        
        }

        printFooter(ucid, 2);
        scanner.close();
    }
}
