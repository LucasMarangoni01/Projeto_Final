package com.pbe.soda_caustica_flanges.service;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Compatibilidade com bancos MySQL anteriores ao vínculo opcional.
 * Hibernate cria o novo esquema, mas pode não relaxar NOT NULL de coluna existente.
 * Não apaga registros, índices, tabelas ou chaves estrangeiras.
 */
@Component
public class MigracaoVinculoOpcionalSensor implements ApplicationRunner {
    private final JdbcTemplate jdbc;

    public MigracaoVinculoOpcionalSensor(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        var colunas = jdbc.queryForList("""
                SELECT IS_NULLABLE FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE()
                  AND TABLE_NAME = 'sensor_monitoramento' AND COLUMN_NAME = 'flange_id'
                """, String.class);
        if (colunas.size() != 1) {
            throw new IllegalStateException("Coluna sensor_monitoramento.flange_id não encontrada; confira o esquema MySQL.");
        }
        if ("NO".equalsIgnoreCase(colunas.getFirst())) {
            jdbc.execute("ALTER TABLE sensor_monitoramento MODIFY COLUMN flange_id BIGINT NULL");
        }
        var tipos = jdbc.queryForList("SELECT COLUMN_TYPE FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sensor_monitoramento' AND COLUMN_NAME = 'tipo'", String.class);
        if (tipos.size() == 1 && tipos.getFirst().toLowerCase(java.util.Locale.ROOT).startsWith("enum(") && !tipos.getFirst().contains("'INVENTARIO_GENERICO'")) {
            String tipo = tipos.getFirst();
            // Só amplia uma lista de constantes conhecidas, sem interpolar valores de cadastro.
            if (!tipo.matches("enum\\('[A-Z_]+'(?:,'[A-Z_]+')*\\)")) throw new IllegalStateException("Tipo legado inesperado; revise a migração do inventário.");
            jdbc.execute("ALTER TABLE sensor_monitoramento MODIFY COLUMN tipo " + tipo.substring(0, tipo.length() - 1) + ",'INVENTARIO_GENERICO') NOT NULL");
        }
        // Ativação cadastral dos vínculos existentes. Não cria leituras.
        jdbc.update("""
                UPDATE sensor_monitoramento
                SET status = 'INSTALADO', data_instalacao = COALESCE(data_instalacao, CURRENT_DATE)
                WHERE tipo IN ('DETECCAO_GAS','INVENTARIO_GENERICO')
                  AND flange_id IS NOT NULL AND arquivado_em IS NULL AND status = 'CADASTRADO'
                """);
    }
}
