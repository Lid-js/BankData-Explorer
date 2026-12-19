package explorer;

import com.fasterxml.jackson.annotation.*;
import java.sql.SQLException;
import java.util.*;

public final class ConsultaIndicador extends Consulta {
    public enum Variavel {
        ROE("Retorno sobre o patrimônio líquido anualizado (%)"),
        Liq("Liquidez (%)"),
        ALA("Alavancagem (vezes)"),
        ROE_ano_aa("ROE acumulado no ano, anualizado (%)"),
        Efic("Rendas de serviços sobre despesas de pessoal (%)"),
        MF("Margem financeira sobre ativo total (%)"),
        DOTAT("Despesas operacionais sobre ativo total (%)"),
        DepTAT("Depósitos sobre ativo total (%)");
        public final String nome;
        Variavel(String nome) { this.nome = nome; }
    }
    private final Variavel indicador;

    @JsonCreator
    public ConsultaIndicador(@JsonProperty("dados") Dados dados,
            @JsonProperty("indicador") Variavel indicador, @JsonProperty("sucessos") int sucessos) {
        super(dados, Categoria.valueOf(Objects.requireNonNull(indicador).name()), sucessos);
        if (!getCodigo().startsWith("IN")) throw new IllegalArgumentException("Prefixo incompatível");
        this.indicador = Objects.requireNonNull(indicador);
    }

    public Variavel getIndicador() { return indicador; }
    @Override public String variavel() { return indicador.name(); }
    @Override public String nomeVariavel() { return indicador.nome; }
    @Override public String unidade() { return indicador == Variavel.ALA ? "vezes" : "%"; }
    @Override public List<Ponto> obterSerie(BaseDados base) throws SQLException {
        return base.indicadores(getDados(), indicador);
    }
    @Override public boolean podeExecutar(BaseDados base) throws SQLException {
        return obterSerie(base).stream().anyMatch(p -> p.valor() != null);
    }
}
