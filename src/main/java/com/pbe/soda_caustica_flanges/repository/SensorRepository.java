package com.pbe.soda_caustica_flanges.repository;

import com.pbe.soda_caustica_flanges.model.Sensor;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SensorRepository extends JpaRepository<Sensor, Long> {

    @EntityGraph(attributePaths = {"flange", "flange.unidade"})
    List<Sensor> findAllByOrderByCodigoIdentificacaoAsc();

    @EntityGraph(attributePaths = {"flange", "flange.unidade"})
    @Override
    Optional<Sensor> findById(Long id);

    @EntityGraph(attributePaths = {"flange", "flange.unidade"})
    List<Sensor> findByFlange_IdIn(List<Long> flangeIds);

    @EntityGraph(attributePaths = {"flange", "flange.unidade"})
    Optional<Sensor> findByCodigoIdentificacaoIgnoreCase(String codigoIdentificacao);

    boolean existsByCodigoIdentificacaoIgnoreCase(String codigoIdentificacao);

    boolean existsByCodigoIdentificacaoIgnoreCaseAndIdNot(
            String codigoIdentificacao,
            Long id
    );

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("SELECT s FROM Sensor s WHERE s.id = :id")
    Optional<Sensor> findParaAlterar(@org.springframework.data.repository.query.Param("id") Long id);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("SELECT s FROM Sensor s WHERE s.flange.id = :id AND s.tipo = :tipo ORDER BY s.id")
    List<Sensor> findVinculadosParaAlterar(@org.springframework.data.repository.query.Param("id") Long id,
            @org.springframework.data.repository.query.Param("tipo") com.pbe.soda_caustica_flanges.model.TipoSensor tipo);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("SELECT s FROM Sensor s WHERE s.flange.id = :id AND s.tipo IN :tipos AND s.arquivadoEm IS NULL ORDER BY s.id")
    List<Sensor> findVinculosInventarioParaAlterar(@org.springframework.data.repository.query.Param("id") Long id,
            @org.springframework.data.repository.query.Param("tipos") List<com.pbe.soda_caustica_flanges.model.TipoSensor> tipos);

    long countByFlange_Id(Long flangeId);
}
