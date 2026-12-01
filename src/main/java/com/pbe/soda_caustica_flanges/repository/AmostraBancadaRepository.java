package com.pbe.soda_caustica_flanges.repository;
import com.pbe.soda_caustica_flanges.model.AmostraBancada;
import org.springframework.data.jpa.repository.JpaRepository;
public interface AmostraBancadaRepository extends JpaRepository<AmostraBancada,Long> {
    boolean existsBySensor_IdAndCodigoMensagem(Long sensorId,String codigoMensagem);
}
