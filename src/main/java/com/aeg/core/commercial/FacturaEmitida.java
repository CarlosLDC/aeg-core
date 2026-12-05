package com.aeg.core.commercial;

import java.math.BigDecimal;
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

import com.aeg.core.security.User;

@Entity
@Table(name = "facturas_emitidas")
public class FacturaEmitida {

    public static final String ESTADO_EMITIDA = "emitida";
    public static final String ESTADO_ANULADA = "anulada";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_factura_comercial", nullable = false)
    private FacturaComercial facturaComercial;

    @Column(name = "numero_factura", length = 50)
    private String numeroFactura;

    @Column(name = "nro_control", length = 50)
    private String nroControl;

    @Column(name = "total", nullable = false, precision = 12, scale = 2)
    private BigDecimal total;

    @Column(name = "tasa_bcv", precision = 12, scale = 4)
    private BigDecimal tasaBcv;

    @Column(name = "estado", nullable = false, length = 30)
    private String estado = ESTADO_EMITIDA;

    @Column(name = "fecha_emision", nullable = false)
    private OffsetDateTime fechaEmision;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "numbered_by")
    private User numberedBy;

    @Column(name = "numbered_at")
    private OffsetDateTime numberedAt;

    @PrePersist
    void onCreate() {
        if (fechaEmision == null) {
            fechaEmision = OffsetDateTime.now();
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

    public FacturaComercial getFacturaComercial() {
        return facturaComercial;
    }

    public void setFacturaComercial(FacturaComercial facturaComercial) {
        this.facturaComercial = facturaComercial;
    }

    public String getNumeroFactura() {
        return numeroFactura;
    }

    public void setNumeroFactura(String numeroFactura) {
        this.numeroFactura = numeroFactura;
    }

    public String getNroControl() {
        return nroControl;
    }

    public void setNroControl(String nroControl) {
        this.nroControl = nroControl;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public void setTotal(BigDecimal total) {
        this.total = total;
    }

    public BigDecimal getTasaBcv() {
        return tasaBcv;
    }

    public void setTasaBcv(BigDecimal tasaBcv) {
        this.tasaBcv = tasaBcv;
    }

    public String getEstado() {
        return estado;
    }

    public void setEstado(String estado) {
        this.estado = estado;
    }

    public OffsetDateTime getFechaEmision() {
        return fechaEmision;
    }

    public void setFechaEmision(OffsetDateTime fechaEmision) {
        this.fechaEmision = fechaEmision;
    }

    public User getNumberedBy() {
        return numberedBy;
    }

    public void setNumberedBy(User numberedBy) {
        this.numberedBy = numberedBy;
    }

    public OffsetDateTime getNumberedAt() {
        return numberedAt;
    }

    public void setNumberedAt(OffsetDateTime numberedAt) {
        this.numberedAt = numberedAt;
    }
}
