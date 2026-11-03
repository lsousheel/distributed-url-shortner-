package dev.linklens;

import java.security.SecureRandom;
import org.springframework.stereotype.Component;

@Component
public class CodeGenerator {
  private static final char[] ALPHABET =
      "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz".toCharArray();
  private final SecureRandom random = new SecureRandom();

  public String next() {
    char[] result = new char[8];
    for (int i = 0; i < result.length; i++) result[i] = ALPHABET[random.nextInt(ALPHABET.length)];
    return new String(result);
  }
}
