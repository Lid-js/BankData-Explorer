package explorer;

import com.fasterxml.jackson.annotation.*;
import java.math.BigDecimal;
import java.util.*;

@JsonTypeInfo(use=JsonTypeInfo.Id.NAME, property="tipo")
@JsonSubTypes({
    @JsonSubTypes.Type(value=ConsultaContabil.class, name="CONTABIL"),
    @JsonSubTypes.Type(value=ConsultaIndicador.class, name="INDICADOR")
})
@JsonAutoDetect(fieldVisibility=JsonAutoDetect.Visibility.ANY, getterVisibility=JsonAutoDetect.Visibility.NONE)
public abstract class Consulta implements Validavel {
    private final Dados dados;
    @JsonIgnore
    private final Categoria categoria; // definida pela variável; não vai para o JSON
    private int sucessos;

    protected Consulta(Dados dados, Categoria categoria, int sucessos) {
        this.dados = Objects.requireNonNull(dados);
        this.categoria = Objects.requireNonNull(categoria);
        if (!setSucessos(sucessos)) throw new IllegalArgumentException("Contador inválido");
    }

    @JsonIgnoreProperties("finalidade")
    public record Dados(String codigo, String titulo, String descricao, 
                        @JsonAlias("idEntidade")
                        @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
                        List<String> instituicoes,
                        int inicio, int fim) {
        public Dados {
            instituicoes = List.copyOf(new LinkedHashSet<>(Objects.requireNonNull(instituicoes)));
            codigo = Codigos.normalizar(codigo);
            if (!Codigos.validar(codigo) || titulo.isBlank() || descricao.isBlank()
                    || instituicoes.isEmpty() || instituicoes.stream().anyMatch(String::isBlank) || inicio > fim)
                throw new IllegalArgumentException("Dados da consulta inválidos");
            indice(inicio);
            indice(fim);
        }
        public int duracao() { return indice(fim) - indice(inicio) + 1; }
    }

    public enum Categoria {
        ATIVO_TOTAL,
        PATRIMONIO_LIQUIDO,
        LUCRO_LIQUIDO,
        DISPONIBILIDADES,
        APLICACOES_INTERFINANCEIRAS,
        CARTEIRA_CREDITO,
        OPERACOES_CREDITO,
        DEPOSITOS_TOTAIS,
        PECLD,
        RESULTADO_INTERMEDIACAO,
        RENDAS_PRESTACAO_SERVICOS,
        RENDAS_TARIFAS,
        DESPESAS_PESSOAL,
        DESPESAS_ADMINISTRATIVAS,
        RESULTADO_ANTES_TRIBUTACAO,
        IR_CSLL,
        ROE,
        Liq,
        ALA,
        ROE_ano_aa,
        Efic,
        MF,
        DOTAT,
        DepTAT
    }
    public Categoria categoria() { return categoria; }
    public record Ponto(String id, String nome, int competencia, String codInst, BigDecimal valor) {}

    public static int indice(int periodo) {
        int mes = periodo % 100;
        if (periodo < 100003 || periodo > 999912 || mes < 3 || mes > 12 || mes % 3 != 0)
            throw new IllegalArgumentException("Use AAAAMM, mês 03, 06, 09 ou 12");
        return periodo / 100 * 4 + mes / 3 - 1;
    }

    public Dados getDados() { return dados; }
    public String getCodigo() { return dados.codigo(); }
    public int getSucessos() { return sucessos; }
    public boolean setSucessos(int n) {
        if (n < 0) return false;
        sucessos = n;
        return true;
    }
    public abstract String variavel();
    public abstract String nomeVariavel();
    public abstract String unidade();
    public abstract List<Ponto> obterSerie(BaseDados base) throws java.sql.SQLException;
    public String toString() {
        return "%s | %s | %s | %s | %d–%d".formatted(getCodigo(),
            dados.titulo(), dados.instituicoes().size() + " inst.", variavel(), dados.inicio(), dados.fim());
    }
}
