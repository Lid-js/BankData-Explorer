package explorer;

@FunctionalInterface
public interface Validavel {
    boolean podeExecutar(BaseDados base) throws java.sql.SQLException;
}

