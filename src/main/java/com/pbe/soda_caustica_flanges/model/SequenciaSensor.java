package com.pbe.soda_caustica_flanges.model;

import jakarta.persistence.*;

/** Reserva persistente de números de inventário. Não é removida ao excluir sensores. */
@Entity
@Table(name = "sequencia_sensor")
public class SequenciaSensor {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    public Long getId() { return id; }
}
