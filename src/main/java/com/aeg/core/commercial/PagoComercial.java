package com.aeg.core.commercial;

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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

import com.aeg.core.security.User;

@Entity
@Table(name = "pagos_comerciales")
public class PagoComercial {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_factura_comercial", nullable = false)
    private FacturaComercial facturaComercial;

    @Column(name = "metodo_banco", nullable = false, length = 30)
    private String metodoBanco;

    @Column(name = "referencia", length = 100)
    private String referencia;

    @Column(name = "monto", precision = 12, scale = 2)
    private BigDecimal monto;

    /** Monto en la moneda original del abono. El motor de facturación suma {@code monto} (USD). */
    @Column(name = "monto_original", precision = 14, scale = 2)
    private BigDecimal montoOriginal;

    @Column(name = "moneda", nullable = false, length = 10)
    private String moneda = "USD";

    @Column(name = "tasa_cambio", nullable = false, precision = 12, scale = 4)
    private BigDecimal tasaCambio = BigDecimal.ONE;

    @Column(name = "cuenta_destino", length = 100)
    private String cuentaDestino;

    @Column(name = "fecha_pago", nullable = false)
    private LocalDate fechaPago;

    @Column(name = "notas")
    private String notas;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "registered_by")
    private User registeredBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = OffsetDateTime.now();
        }
        if (fechaPago == null) {
            fechaPago = LocalDate.now();
        }
        if (moneda == null || moneda.isBlank()) {
            moneda = "USD";
        }
        if (tasaCambio == null) {
            tasaCambio = BigDecimal.ONE;
        }
        if (montoOriginal == null) {
            montoOriginal = monto;
        }
    }

    public Long getId() {
        return id;
    }

    public FacturaComercial getFacturaComercial() {
        return facturaComercial;
    }

    public void setFacturaComercial(FacturaComercial facturaComercial) {
        this.facturaComercial = facturaComercial;
    }

    public Long getFacturaComercialId() {
        return facturaComercial != null ? facturaComercial.getId() : null;
    }

    public String getMetodoBanco() {
        return metodoBanco;
    }

    public void setMetodoBanco(String metodoBanco) {
        this.metodoBanco = metodoBanco;
    }

    public String getReferencia() {
        return referencia;
    }

    public void setReferencia(String referencia) {
        this.referencia = referencia;
    }

    public BigDecimal getMonto() {
        return monto;
    }

    public void setMonto(BigDecimal monto) {
        this.monto = monto;
    }

    public BigDecimal getMontoOriginal() {
        return montoOriginal;
    }

    public void setMontoOriginal(BigDecimal montoOriginal) {
        this.montoOriginal = montoOriginal;
    }

    public String getMoneda() {
        return moneda;
    }

    public void setMoneda(String moneda) {
        this.moneda = moneda;
    }

    public BigDecimal getTasaCambio() {
        return tasaCambio;
    }

    public void setTasaCambio(BigDecimal tasaCambio) {
        this.tasaCambio = tasaCambio;
    }

    public String getCuentaDestino() {
        return cuentaDestino;
    }

    public void setCuentaDestino(String cuentaDestino) {
        this.cuentaDestino = cuentaDestino;
    }

    public LocalDate getFechaPago() {
        return fechaPago;
    }

    public void setFechaPago(LocalDate fechaPago) {
        this.fechaPago = fechaPago;
    }

    public String getNotas() {
        return notas;
    }

    public void setNotas(String notas) {
        this.notas = notas;
    }

    public User getRegisteredBy() {
        return registeredBy;
    }

    public void setRegisteredBy(User registeredBy) {
        this.registeredBy = registeredBy;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(OffsetDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
