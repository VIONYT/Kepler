// java -cp "<Kepler-Web dist>/lib/*" Argon2Hash.java <password>... -> one hash per line, made with the game
// server's encoder (Kepler.getPasswordEncoder), so web login and TRY_LOGIN accept it. Used by webclient.hash_password().
public class Argon2Hash {
    public static void main(String[] args) {
        for (String password : args) {
            System.out.println(org.alexdev.kepler.Kepler.getPasswordEncoder().encode(password));
        }
    }
}
