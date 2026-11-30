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
    }
}
