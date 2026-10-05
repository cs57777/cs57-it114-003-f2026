package M2;
// copilot: disable
// @ts-nocheck

public class Scenario4 extends BaseClass {
    private static String[] array1 = { "hello world!", "java programming", "special@#$%^&characters", "numbers 123 456",
            "mIxEd CaSe InPut!" };
    private static String[] array2 = { "hello world", "java programming", "this is a title case test",
            "capitalize every word", "mixEd CASE input" };
    private static String[] array3 = { "  hello   world  ", "java    programming  ",
            "  extra    spaces  between   words   ",
            "      leading and trailing spaces      ", "multiple      spaces" };
    private static String[] array4 = { "hello world", "java programming", "short", "a", "even" };

    private static void transformText(String[] arr, int arrayNumber) {
        // Only make edits between the designated "Start" and "End" comments
        printScenario4ArrayInfo(arr, arrayNumber);
        // This should be solved without Copilot auto-completion, to toggle it, click the Copilot chat bubble at the top of the editor.
        //  Configure inline suggestions to "Disabled Inline Suggestions" (or similar) when writing code for this problem.

        // Challenge 1: Remove non-alphanumeric characters except spaces
        // Challenge 2: Convert text to Title Case
        // Challenge 3: Remove leading/trailing spaces and remove duplicate spaces between words
        // Result 1-3: Assign final phrase to `placeholderForModifiedPhrase`
        // Challenge 4 (extra credit): Extract up to middle 3 characters (beginning starts at middle of phrase, exclude the first and last character for shorter phrases)
        // Assign result to 'placeholderForMiddleCharacters'
        // If not enough characters in a word, instead assign "Not enough characters" to `placeholderForMiddleCharacters`
 
        // Step 1: sketch out plan using comments (include ucid and date)
        // Step 2: Add/commit your outline of comments (required for full credit)
        // Step 3: Add code to solve the problem (add/commit as needed)
        String placeholderForModifiedPhrase = "";
        String placeholderForMiddleCharacters = "";
        
        for(int i = 0; i <arr.length; i++){
            // Start Solution Edits
            
            // Chehek Sharad M2 Homework edits 10/05/26
            // For challenge 1, create a loop to go through each value in the array. Then, create a loop to go through every character in the value.
            // Check if each character is alphanumeric or a space; if so, leave it, if not, delete it from the string.
            // For challenge 2, capitalize the first letter of each value. Check again if the characters in the value are a space. If so, capitalize its index+1 in the string.
            // For challenge 3, check again if the character is a space. If so, make sure there is a nonspace character before AND after it.

            String shortened = "";
            for (int x =0; x<arr[i].length(); x++) {
                char rn = arr[i].charAt(x);
                if (Character.isAlphabetic(rn) || Character.isDigit(rn) || rn == ' ') {
                    shortened = shortened + rn;
                }
            }
            shortened = shortened.trim();
            shortened = shortened.replaceAll(" +"," ");
            // done removing characters 

            String titleCase = "";
            for (int x=0; x<shortened.length(); x++) {
                char rn = shortened.charAt(x);
                if (x==0 || shortened.charAt(x-1) == ' ') {
                    titleCase = titleCase + Character.toUpperCase(rn);
                }
                else {
                    titleCase = titleCase + Character.toLowerCase(rn);
                }
            }

            placeholderForModifiedPhrase = titleCase;

            // End Solution Edits
            System.out.println(String.format("Index[%d] \"%s\" | Middle: \"%s\"",i, placeholderForModifiedPhrase, placeholderForMiddleCharacters));
        }
        System.out.println("");
        System.out.println("______________________________________");
    }

    public static void main(String[] args) {
        final String ucid = "cs57"; // <-- change to your UCID
        // No edits below this line
        printHeader(ucid, 4);

        transformText(array1, 1);
        transformText(array2, 2);
        transformText(array3, 3);
        transformText(array4, 4);
        printFooter(ucid, 4);
    }

}
