package explorer;

import java.util.*;
import java.nio.file.*;
import java.io.IOException;
import com.fasterxml.jackson.databind.*;

public final class Catalogo {
    private final List<Consulta> itens = new ArrayList<>();
    private final String[][] indice = { {}, {} };
    private static final ObjectMapper JSON = new ObjectMapper()
        .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    public record Arquivo(String base, List<Consulta> consultas) {}
    public record Resumo(int total, int contabeis, int indicadores) {}
    public record Destaque(Consulta consulta, String motivo) {}

    public List<Consulta> listar() { return List.copyOf(itens); }
    private int linha(String codigo) { return codigo.startsWith("CT") ? 0 : 1; }
    public String proximo(String prefixo) {
        String[] fila = indice[linha(prefixo)];
        int n = fila.length == 0 ? 1 : Integer.parseInt(fila[fila.length-1].substring(2)) + 1;
        if (n > 9999) throw new IllegalStateException("Códigos esgotados");
        return prefixo + String.format(Locale.ROOT, "%04d", n);
    }
    public void adicionar(Consulta c) {
        String codigo = c.getCodigo();
        int i = linha(codigo);
        if (busca(indice[i], codigo) >= 0) throw new IllegalArgumentException("Código repetido");
        itens.add(c);
        String[] fila = Arrays.copyOf(indice[i], indice[i].length + 1);
        fila[fila.length - 1] = codigo;
        Arrays.sort(fila);
        indice[i] = fila;
    }
    public void excluir(Consulta consulta) {
        if (!itens.remove(consulta)) throw new IllegalArgumentException("Consulta inexistente");
        String codigo = consulta.getCodigo();
        int i = linha(codigo);
        String[] restantes = new String[indice[i].length - 1];
        int posicao = 0;
        for (String atual : indice[i]) {
            if (!atual.equals(codigo)) restantes[posicao++] = atual;
        }
        indice[i] = restantes;
    }

    public static int busca(String[] fila, String codigo) {
        int inicio = 0, fim = fila.length - 1;
        while (inicio <= fim) {
            int meio = inicio + (fim - inicio) / 2;
            int cmp = fila[meio].compareTo(codigo);
            if (cmp == 0) return meio;
            if (cmp < 0) inicio = meio + 1;
            else fim = meio - 1;
        }
        return -1;
    }
    public Consulta localizar(String entrada) {
        String codigo = Codigos.normalizar(entrada);
        if (!Codigos.validar(codigo)) throw new IllegalArgumentException("Código inválido");
        int i = linha(codigo), j = busca(indice[i], codigo);
        if (j < 0) throw new IllegalArgumentException("Consulta inexistente");
        System.out.printf("Encontrada na estrutura de busca: linha %d (%s), posição %d (contagem a partir de 0)%n",
                i, i == 0 ? "contábeis" : "indicadores", j);
        for (Consulta consulta : itens) {
            if (consulta.getCodigo().equals(codigo)) return consulta;
        }
        throw new IllegalStateException("Código sem consulta correspondente");
    }
    public static List<Consulta> filtrar(List<Consulta> todas, FiltroConsulta criterio) {
        List<Consulta> resultado = new ArrayList<>();
        for (Consulta consulta : todas) {
            if (criterio.aceita(consulta)) resultado.add(consulta);
        }
        return resultado;
    }
    public long contar(Consulta.Categoria categoria) {
        int quantidade = 0;
        for (Consulta consulta : itens) {
            if (consulta.categoria() == categoria) quantidade++;
        }
        return quantidade;
    }
    public Resumo resumo() {
        return new Resumo(itens.size(), indice[0].length, indice[1].length);
    }
    public Optional<Destaque> destaque() {
        Consulta melhor = null;
        for (Consulta atual : itens) {
            if (atual.getSucessos() == 0) continue;
            if (melhor == null || atual.getSucessos() > melhor.getSucessos()) {
                melhor = atual;
            } else if (atual.getSucessos() == melhor.getSucessos()
                    && atual.getCodigo().compareTo(melhor.getCodigo()) < 0) {
                melhor = atual;
            }
        }
        if (melhor == null) return Optional.empty();
        return Optional.of(new Destaque(melhor, "Maior número de execuções com sucesso"));
    }
    public void salvar(Path arquivo, String versao) throws IOException {
        Path temporario = Files.createTempFile(arquivo.toAbsolutePath().getParent(), "catalogo", ".tmp");
        try {
            JSON.writerWithDefaultPrettyPrinter().writeValue(temporario.toFile(), new Arquivo(versao, itens));
            Files.move(temporario, arquivo, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temporario); }
    }
    public static Catalogo carregar(Path arquivo, BaseDados base, String versao)
            throws IOException, java.sql.SQLException {
        Arquivo dados = JSON.readValue(arquivo.toFile(), Arquivo.class);
        if (dados == null || dados.consultas() == null) throw new IOException("Catálogo inválido");
        if (!versao.equals(dados.base())) System.out.println("A versão da base mudou.");
        Catalogo novo = new Catalogo();
        for (Consulta c : dados.consultas()) {
            if (c == null) throw new IOException("Consulta nula");
            base.verificar(c.getDados());
            novo.adicionar(c);
        }
        return novo;
    }
}
