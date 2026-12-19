package explorer;

import java.util.*;
import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;

public final class ServicoConsulta {
    public record Resultado(Consulta consulta, List<Consulta.Ponto> pontos, int presentes) {
        public String cobertura() { return presentes == pontos.size() ? "COMPLETA" : "PARCIAL"; }
        private String formatarValor(java.math.BigDecimal valor) {
            if (valor == null) return "ausente";
            Locale brasil = Locale.forLanguageTag("pt-BR");
            if (consulta instanceof ConsultaContabil) {
                return String.format(brasil, "%,.2f", valor.movePointLeft(9));
            }
            if (consulta.unidade().equals("%")) {
                return String.format(brasil, "%.2f%%", valor.movePointRight(2));
            }
            return String.format(brasil, "%,.2f", valor);
        }

        private static final int LARGURA = 18;

        private List<String> quebrarNome(String nome) {
            List<String> linhas = new ArrayList<>();
            nome = nome.strip();
            while (nome.length() > LARGURA) {
                int corte = nome.lastIndexOf(' ', LARGURA);
                if (corte <= 0) corte = LARGURA;
                linhas.add(nome.substring(0, corte));
                nome = nome.substring(corte).stripLeading();
            }
            linhas.add(nome);
            return linhas;
        }

        private void imprimirColuna(String texto) {
            System.out.printf(" | %" + LARGURA + "s", texto);
        }

        public void mostrar() {
            System.out.println(consulta);
            int trimestres = consulta.getDados().duracao();
            int bancos = consulta.getDados().instituicoes().size();
            // Os nomes dos indicadores já trazem a unidade, por exemplo "Liquidez (%)".
            String cabecalho = consulta instanceof ConsultaContabil
                    ? consulta.nomeVariavel() + " (R$ bilhões)" : consulta.nomeVariavel();

            // Cada banco tem um bloco de trimestres, inclusive os sem valor.
            for (int inicio = 0; inicio < bancos; inicio += 5) {
                int fim = Math.min(inicio + 5, bancos);
                System.out.println("\n" + cabecalho);
                List<List<String>> colunas = new ArrayList<>();
                int altura = 0;
                for (int banco = inicio; banco < fim; banco++) {
                    String nome = pontos.get(banco * trimestres).nome();
                    List<String> linhas = quebrarNome(nome);
                    colunas.add(linhas);
                    altura = Math.max(altura, linhas.size());
                }
                System.out.println();
                for (int linha = 0; linha < altura; linha++) {
                    System.out.printf("%-7s", linha == altura - 1 ? "Período" : "");
                    for (List<String> coluna : colunas) {
                        int posicao = linha - (altura - coluna.size());
                        imprimirColuna(posicao < 0 ? "" : coluna.get(posicao));
                    }
                    System.out.println();
                }
                System.out.println("-".repeat(7 + (LARGURA + 3) * colunas.size()));
                for (int t = 0; t < trimestres; t++) {
                    System.out.printf("%-7d", pontos.get(t).competencia());
                    for (int banco = inicio; banco < fim; banco++) {
                        var ponto = pontos.get(banco * trimestres + t);
                        imprimirColuna(formatarValor(ponto.valor()));
                    }
                    System.out.println();
                }
            }
            System.out.printf("Cobertura %s — %d/%d%n", cobertura(), presentes, pontos.size());
        }
        // Formato pensado para o Excel em português: acentos corretos e vírgula decimal.
        // Valor vazio indica ausência de dado no trimestre.
        public void exportar(Path arquivo) throws IOException {
            try (var out = Files.newBufferedWriter(arquivo, StandardOpenOption.CREATE_NEW)) {
                out.write('\uFEFF'); // marca UTF-8 (BOM): faz o Excel ler os acentos corretamente
                out.write("Consulta;Instituição;IdEntidade;AnoMes;Variável;Valor%n".formatted());
                for (var p : pontos) {
                    String valor = "";
                    if (p.valor() != null) {
                        valor = p.valor().toPlainString().replace('.', ',');
                        // Com o sinal %, o Excel guarda 0,0385 e exibe 3,85%: valor correto e formatado.
                        if (consulta.unidade().equals("%")) {
                            valor = p.valor().movePointRight(2).toPlainString().replace('.', ',') + "%";
                        }
                    }
                    out.write("%s;%s;%s;%d;%s;%s%n".formatted(consulta.getCodigo(), entreAspas(p.nome()),
                        p.id(), p.competencia(), entreAspas(consulta.nomeVariavel()), valor));
                }
            }
        }

        // Aspas protegem textos que contenham ; ou vírgula.
        private static String entreAspas(String texto) {
            return "\"" + texto.replace("\"", "\"\"") + "\"";
        }
    }

    public Resultado executar(Consulta c, BaseDados base) throws java.sql.SQLException, ConsultaSemDadosException {
        if (!c.podeExecutar(base)) throw new ConsultaSemDadosException(c);
        var serie = c.obterSerie(base);
        int presentes = (int) serie.stream().filter(p -> p.valor() != null).count();
        c.setSucessos(Math.incrementExact(c.getSucessos()));
        return new Resultado(c, serie, presentes);
    }

    public void registrar(Path arquivo, String codigo, String versao, String status) throws IOException {
        try (var out = Files.newBufferedWriter(arquivo, StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
            out.write("%s | %s | %s | %s%n".formatted(LocalDateTime.now(), codigo, versao,
                status.replace('\n',' ').replace('\r',' ')));
        }
    }

    // Lê de volta todas as linhas gravadas por registrar.
    public List<String> lerHistorico(Path arquivo) throws IOException {
        if (Files.notExists(arquivo)) return List.of();
        return Files.readAllLines(arquivo);
    }
}
