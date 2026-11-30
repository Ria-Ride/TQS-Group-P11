package pt.ua.deti.tqs.p11.adapter.in.web.validation;

/**
 * KAN-735: text from the client with a NUL character (U+0000). PostgreSQL cannot store it, so it is
 * refused at the edge of the API, reported as 400 on the field or parameter that held it.
 */
public class NulCharacterException extends IllegalArgumentException {

  /** The message shown on the field, like the other validation errors. */
  public static final String MESSAGE = "must not contain the NUL character";

  private static final char NUL = '\0';

  public NulCharacterException() {
    super(MESSAGE);
  }

  /** The text unchanged, or this exception when it has a NUL character. */
  public static String requireNoNul(String text) {
    if (text != null && text.indexOf(NUL) >= 0) {
      throw new NulCharacterException();
    }
    return text;
  }
}
