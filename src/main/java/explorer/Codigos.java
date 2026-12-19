package explorer;

import java.util.Locale;

public final class Codigos {
    private Codigos() {}
    public static String[] separarCampos(String linha) {
        if (linha == null || linha.isBlank()) throw new IllegalArgumentException("Linha vazia");
        String[] partes = linha.split(";", -1);
        if (partes.length != 4) throw new IllegalArgumentException("Esperados quatro campos");
        return partes;
    }
    public static String normalizar(String entrada) {
        String s = entrada == null ? "" : entrada.replace(" ", "").toUpperCase(Locale.ROOT);
        return s.startsWith("-", 2) ? s.substring(0, 2) + s.substring(3) : s;
    }
    public static boolean validar(String s) {
        if (s == null || s.length() != 6 || !(s.startsWith("CT") || s.startsWith("IN"))) return false;
        for (int i = 2; i < 6; i++)
            if (!Character.isDigit(s.charAt(i)) || s.charAt(i) > '9') return false;
        return !s.endsWith("0000");
    }
    public static boolean[] validar(String[] codigos) {
        boolean[] resultado = new boolean[codigos.length];
        for (int i = 0; i < codigos.length; i++) resultado[i] = validar(codigos[i]);
        return resultado;
    }
}

