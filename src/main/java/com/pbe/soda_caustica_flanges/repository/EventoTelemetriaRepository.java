package com.pbe.soda_caustica_flanges.repository;
import com.pbe.soda_caustica_flanges.model.EventoTelemetria;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDateTime;
import java.util.List;
public interface EventoTelemetriaRepository extends JpaRepository<EventoTelemetria,Long> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("SELECT e FROM EventoTelemetria e WHERE e.id=:id")
    java.util.Optional<EventoTelemetria> findParaReconhecer(@org.springframework.data.repository.query.Param("id") Long id);
    @org.springframework.data.jpa.repository.Query("SELECT e FROM EventoTelemetria e WHERE e.sensor.id=:sensorId AND e.ocorridoEm>=:inicio AND e.reconhecidoEm IS NULL AND e.tipo IN ('FAIXA_ELEVADA','FAIXA_EMERGENCIA') ORDER BY e.id DESC")
    List<EventoTelemetria> findCriticosPendentes(@org.springframework.data.repository.query.Param("sensorId") Long sensorId,@org.springframework.data.repository.query.Param("inicio") LocalDateTime inicio);
    List<EventoTelemetria> findTop20BySensor_IdAndOcorridoEmGreaterThanEqualOrderByIdDesc(Long sensorId,LocalDateTime inicio);
}
