package com.pbe.soda_caustica_flanges.repository;

import com.pbe.soda_caustica_flanges.model.Sensor;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SensorRepository extends JpaRepository<Sensor, Long> {

    @EntityGraph(attributePaths = {"flange", "flange.unidade", "flangesAdicionais"})
    List<Sensor> findAllByOrderByCodigoIdentificacaoAsc();

    @EntityGraph(attributePaths = {"flange", "flange.unidade", "flangesAdicionais"})
    @Override
    Optional<Sensor> findById(Long id);

    @EntityGraph(attributePaths = {"flange", "flange.unidade", "flangesAdicionais"})
    @org.springframework.data.jpa.repository.Query("SELECT DISTINCT s FROM Sensor s LEFT JOIN s.flange p LEFT JOIN s.flangesAdicionais f WHERE p.id IN :flangeIds OR f.id IN :flangeIds")
    List<Sensor> findByFlange_IdIn(@org.springframework.data.repository.query.Param("flangeIds") List<Long> flangeIds);

    @EntityGraph(attributePaths = {"flange", "flange.unidade", "flangesAdicionais"})
    Optional<Sensor> findByCodigoIdentificacaoIgnoreCase(String codigoIdentificacao);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("SELECT s FROM Sensor s WHERE LOWER(s.codigoIdentificacao) = LOWER(:codigo)")
    Optional<Sensor> findCodigoParaAlterar(@org.springframework.data.repository.query.Param("codigo") String codigo);

    @org.springframework.data.jpa.repository.Query("SELECT s.id FROM Sensor s WHERE s.arquivadoEm IS NULL AND s.ultimaAmostraBancadaEm < :limite AND (s.telemetriaEstado IS NULL OR s.telemetriaEstado <> 'SEM_COMUNICACAO')")
    List<Long> candidatosTelemetriaExpirada(@org.springframework.data.repository.query.Param("limite") java.time.LocalDateTime limite);

    @org.springframework.data.jpa.repository.Query("SELECT s.id FROM Sensor s WHERE s.arquivadoEm IS NULL AND s.tipo IN :tipos AND (s.telemetriaLimiteAviso IS NULL OR s.telemetriaLimiteElevado IS NULL OR s.telemetriaLimiteAviso < 20 OR s.telemetriaLimiteElevado > 1023 OR s.telemetriaLimiteElevado - s.telemetriaLimiteAviso <= 20) ORDER BY s.id")
    List<Long> idsSemFaixasValidas(@org.springframework.data.repository.query.Param("tipos") List<com.pbe.soda_caustica_flanges.model.TipoSensor> tipos);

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
    @org.springframework.data.jpa.repository.Query("SELECT s FROM Sensor s WHERE (s.flange.id = :id OR EXISTS (SELECT f.id FROM Sensor x JOIN x.flangesAdicionais f WHERE x.id = s.id AND f.id = :id)) AND s.tipo IN :tipos AND s.arquivadoEm IS NULL ORDER BY s.id")
    List<Sensor> findVinculosInventarioParaAlterar(@org.springframework.data.repository.query.Param("id") Long id,
            @org.springframework.data.repository.query.Param("tipos") List<com.pbe.soda_caustica_flanges.model.TipoSensor> tipos);

    @org.springframework.data.jpa.repository.Query("SELECT COUNT(DISTINCT s.id) FROM Sensor s LEFT JOIN s.flange p LEFT JOIN s.flangesAdicionais f WHERE p.id = :flangeId OR f.id = :flangeId")
    long countByFlange_Id(@org.springframework.data.repository.query.Param("flangeId") Long flangeId);
}
