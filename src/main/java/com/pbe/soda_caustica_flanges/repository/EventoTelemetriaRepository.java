package com.pbe.soda_caustica_flanges.repository;
import com.pbe.soda_caustica_flanges.model.EventoTelemetria;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDateTime;
import java.util.List;
public interface EventoTelemetriaRepository extends JpaRepository<EventoTelemetria,Long> {
    List<EventoTelemetria> findTop20BySensor_IdAndOcorridoEmGreaterThanEqualOrderByIdDesc(Long sensorId,LocalDateTime inicio);
}
