package com.aeg.core.commercial;

import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import com.aeg.core.distributor.Distributor;
import com.aeg.core.security.User;

@Entity
@Table(name = "guias_despacho")
public class GuiaDespacho {

    public static final String ESTADO_EMITIDA = "emitida";
    public static final String ESTADO_ANULADA = "anulada";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "nro_guia", nullable = false, length = 50)
    private String nroGuia;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_factura_comercial", nullable = false)
    private FacturaComercial facturaComercial;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_distribuidor")
    private Distributor distributor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    @Column(name = "notas")
    private String notas;

    @Column(name = "fecha_despacho", nullable = false)
    private OffsetDateTime fechaDespacho;

    @Column(name = "estado", nullable = false, length = 30)
    private String estado = ESTADO_EMITIDA;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @PrePersist
    void onCreate() {
        OffsetDateTime now = OffsetDateTime.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (fechaDespacho == null) {
            fechaDespacho = now;
        }
        if (estado == null || estado.isBlank()) {
            estado = ESTADO_EMITIDA;
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getNroGuia() {
        return nroGuia;
    }

    public void setNroGuia(String nroGuia) {
        this.nroGuia = nroGuia;
    }

    public FacturaComercial getFacturaComercial() {
        return facturaComercial;
    }

    public void setFacturaComercial(FacturaComercial facturaComercial) {
        this.facturaComercial = facturaComercial;
    }

    public Distributor getDistributor() {
        return distributor;
    }

    public void setDistributor(Distributor distributor) {
        this.distributor = distributor;
    }

    public User getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(User createdBy) {
        this.createdBy = createdBy;
    }

    public String getNotas() {
        return notas;
    }

    public void setNotas(String notas) {
        this.notas = notas;
    }

    public OffsetDateTime getFechaDespacho() {
        return fechaDespacho;
    }

    public void setFechaDespacho(OffsetDateTime fechaDespacho) {
        this.fechaDespacho = fechaDespacho;
    }

    public String getEstado() {
        return estado;
    }

    public void setEstado(String estado) {
        this.estado = estado;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(OffsetDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
