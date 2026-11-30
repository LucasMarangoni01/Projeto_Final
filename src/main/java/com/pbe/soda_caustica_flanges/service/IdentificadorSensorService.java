package com.pbe.soda_caustica_flanges.service;

import com.pbe.soda_caustica_flanges.model.SequenciaSensor;
import com.pbe.soda_caustica_flanges.repository.SequenciaSensorRepository;
import com.pbe.soda_caustica_flanges.repository.SensorRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.util.Locale;

@Service
public class IdentificadorSensorService {
    private final SequenciaSensorRepository sequencias;
    private final SensorRepository sensores;

    public IdentificadorSensorService(SequenciaSensorRepository sequencias, SensorRepository sensores) {
        this.sequencias = sequencias;
        this.sensores = sensores;
    }

    /** AUTO_INCREMENT coordena requisições concorrentes no banco, sem MAX + 1. */
    @Transactional(propagation = Propagation.MANDATORY)
    public String gerar() {
        String codigo;
        do {
            Long numero = sequencias.saveAndFlush(new SequenciaSensor()).getId();
            codigo = String.format(Locale.ROOT, "SENSOR-%04d", numero);
            // Códigos legados e arquivados continuam reservados.
        } while (sensores.existsByCodigoIdentificacaoIgnoreCase(codigo));
        return codigo;
    }
}
