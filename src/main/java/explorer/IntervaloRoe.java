package explorer;

import java.util.Locale;
import java.util.Scanner;

// Exercício 3: estimativa intervalar do ROE de vários bancos, com sentinela e resumo.
// As faixas de classificação são ilustrativas, escolhidas para o exercício,
// e não são critérios do Banco Central.
public final class IntervaloRoe {

    public static final String SENTINELA = "FIM";
    private static final Locale BRASIL = Locale.forLanguageTag("pt-BR");
    // Limites da classificação do banco, em pontos percentuais (ilustrativos).
    private static final double LIMITE_TENDENCIA = 5.0; // diferença entre as metades
    private static final double DESVIO_ESTAVEL = 3.0;
    private static final double DESVIO_VOLATIL = 7.0;
    // Faixa aceita para cada ROE, em %. Larga para aceitar trimestres atípicos reais.
    private static final double ROE_MINIMO = -200.0;
    private static final double ROE_MAXIMO = 200.0;

    // t de Student, 95%, bilateral, para 1 a 30 graus de liberdade (posição 0 = 1 g.l.)
    private static final double[] T95 = {
        12.706, 4.303, 3.182, 2.776, 2.571, 2.447, 2.365, 2.306, 2.262, 2.228,
         2.201, 2.179, 2.160, 2.145, 2.131, 2.120, 2.110, 2.101, 2.093, 2.086,
         2.080, 2.074, 2.069, 2.064, 2.060, 2.056, 2.052, 2.048, 2.045, 2.042 };

    private IntervaloRoe() {}

    // Permite rodar o exercício sozinho, fora do menu.
    public static void main(String[] args) {
        analisar(new Scanner(System.in));
    }

    // Chamado pela opção 7 do menu. Não fecha o Scanner, que é o mesmo do menu.
    public static void analisar(Scanner teclado) {
        System.out.println("\n  ESTIMAR INTERVALO DO ROE");
        System.out.println("  Cole os ROEs trimestrais de um banco, em %, do mais antigo para o mais recente,");
        System.out.println("  separados por ponto e vírgula.");
        System.out.println("  Faixas de classificação ilustrativas, não oficiais.");

        int analisados = 0, invalidos = 0;
        int estaveis = 0, moderados = 0, volateis = 0, emQueda = 0, emAlta = 0;
        String atencao = "";   // bancos em queda ou voláteis

        while (true) {
            System.out.print("\nBanco (" + SENTINELA + " para encerrar) > ");
            String banco = teclado.nextLine().strip();
            if (banco.equalsIgnoreCase(SENTINELA)) break;

            System.out.print("ROEs dos trimestres (%) > ");
            String linha = teclado.nextLine();
            double[] roes = lerValores(linha);

            // A mensagem diz exatamente qual valor impediu a análise.
            String erro = validar(linha, roes);
            if (erro != null) {
                System.out.println("  Entrada inválida: " + erro);
                invalidos++;
                continue;
            }

            int n = roes.length;
            double media = media(roes);
            double desvio = desvio(roes, media);
            double t = valorCritico(n);
            double margemMedia = t * desvio / Math.sqrt(n);
            double primeira = mediaPrimeiraMetade(roes);
            double segunda = mediaSegundaMetade(roes);
            String situacao = classificarBanco(segunda - primeira, desvio);

            System.out.println("  " + banco + " · " + n + " trimestres");
            System.out.println(fmt("  ROE médio %.1f%% · desvio-padrão %.1f p.p.", media, desvio));
            System.out.println(fmt("  Estimativa intervalar do ROE médio (IC 95%%, %s): %.1f%% a %.1f%%",
                    metodo(n), media - margemMedia, media + margemMedia));
            System.out.println(fmt("  Tendência: 1ª metade %.1f%% · 2ª metade %.1f%% (%+.1f p.p.) -> %s",
                    primeira, segunda, segunda - primeira, descreverTendencia(segunda - primeira)));
            System.out.println("  Situação: " + situacao + " " + motivo(situacao, desvio));

            analisados++;
            switch (situacao) {
                case "ESTÁVEL" -> estaveis++;
                case "MODERADO" -> moderados++;
                case "VOLÁTIL" -> volateis++;
                case "EM QUEDA" -> emQueda++;
                default -> emAlta++;
            }
            if (situacao.equals("EM QUEDA") || situacao.equals("VOLÁTIL"))
                atencao += (atencao.isEmpty() ? "" : ", ") + banco + " (" + situacao.toLowerCase(BRASIL) + ")";
        }

        System.out.println("\n  RESUMO");
        System.out.println("  Bancos analisados: " + analisados + " | Inválidos: " + invalidos);
        System.out.println("  Estáveis: " + estaveis + " | Moderados: " + moderados + " | Voláteis: " + volateis
                + " | Em queda: " + emQueda + " | Em alta: " + emAlta);
        if (!atencao.isEmpty()) System.out.println("  Pedem atenção: " + atencao);
    }

    // Separa "39,5; 24,4", espaços ou tabulação (linha copiada do Excel), sem partes vazias.
    static String[] partes(String linha) {
        String[] brutas = linha.replace('\t', ';').replace(' ', ';').split(";");
        int quantidade = 0;
        for (String parte : brutas) if (!parte.isEmpty()) quantidade++;
        String[] partes = new String[quantidade];
        int i = 0;
        for (String parte : brutas) if (!parte.isEmpty()) partes[i++] = parte;
        return partes;
    }

    // Devolve null se algum valor não for número.
    static double[] lerValores(String linha) {
        String[] partes = partes(linha);
        double[] valores = new double[partes.length];
        try {
            for (int i = 0; i < partes.length; i++) valores[i] = Double.parseDouble(partes[i].replace(',', '.'));
        } catch (NumberFormatException e) {
            return null;
        }
        return valores;
    }

    // Devolve a mensagem de erro, ou null se a entrada estiver válida.
    static String validar(String linha, double[] roes) {
        if (roes == null) {
            for (String parte : partes(linha)) {
                try {
                    Double.parseDouble(parte.replace(',', '.'));
                } catch (NumberFormatException e) {
                    return "\"" + parte + "\" não é um número. Use vírgula decimal e ponto e vírgula entre os valores.";
                }
            }
        }
        if (roes.length < 2) return "informe pelo menos 2 ROEs.";
        for (int i = 0; i < roes.length; i++) {
            // Condição composta: abaixo do mínimo OU acima do máximo.
            if (roes[i] < ROE_MINIMO || roes[i] > ROE_MAXIMO)
                return fmt("o %dº valor (%.1f) está fora de %.0f a %.0f.", i + 1, roes[i], ROE_MINIMO, ROE_MAXIMO);
        }
        return null;
    }

    static double media(double[] valores) {
        double soma = 0;
        for (double v : valores) soma += v;
        return soma / valores.length;
    }

    static double desvio(double[] valores, double media) {
        double somaQuadrados = 0;
        for (double v : valores) somaQuadrados += (v - media) * (v - media);
        return Math.sqrt(somaQuadrados / (valores.length - 1));
    }

    // Valor crítico para 95%: t de Student com até 30 g.l.; acima disso, z = 1,96.
    static double valorCritico(int n) {
        int grausLiberdade = n - 1;
        if (grausLiberdade <= 30) return T95[grausLiberdade - 1];
        return 1.96;
    }

    static String metodo(int n) {
        return n - 1 <= 30 ? "t de Student, " + (n - 1) + " g.l." : "z = 1,96";
    }

    // Média dos trimestres mais antigos (primeira metade, em ordem cronológica).
    static double mediaPrimeiraMetade(double[] valores) {
        int metade = valores.length / 2;
        double soma = 0;
        for (int i = 0; i < metade; i++) soma += valores[i];
        return soma / metade;
    }

    // Média dos trimestres mais recentes. Com quantidade ímpar, o do meio fica de fora.
    static double mediaSegundaMetade(double[] valores) {
        int metade = valores.length / 2;
        double soma = 0;
        for (int i = valores.length - metade; i < valores.length; i++) soma += valores[i];
        return soma / metade;
    }

    static String descreverTendencia(double tendencia) {
        if (tendencia <= -LIMITE_TENDENCIA) return "em queda";
        if (tendencia >= LIMITE_TENDENCIA) return "em alta";
        return "sem tendência";
    }

    // Explica de onde veio a situação: da tendência ou da oscilação.
    static String motivo(String situacao, double desvio) {
        if (situacao.equals("EM QUEDA") || situacao.equals("EM ALTA")) return "(mudou de patamar)";
        return fmt("(oscila %.1f p.p. em torno da média)", desvio);
    }

    // Primeiro olha a tendência (mudança de patamar); sem tendência, olha o quanto oscila.
    static String classificarBanco(double tendencia, double desvio) {
        if (tendencia <= -LIMITE_TENDENCIA) return "EM QUEDA";
        if (tendencia >= LIMITE_TENDENCIA) return "EM ALTA";
        if (desvio <= DESVIO_ESTAVEL) return "ESTÁVEL";
        if (desvio <= DESVIO_VOLATIL) return "MODERADO";
        return "VOLÁTIL";
    }

    private static String fmt(String formato, Object... valores) {
        return String.format(BRASIL, formato, valores);
    }
}
