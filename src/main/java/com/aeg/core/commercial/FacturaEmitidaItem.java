package com.aeg.core.commercial;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "factura_emitida_items")
public class FacturaEmitidaItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_factura_emitida", nullable = false)
    private FacturaEmitida facturaEmitida;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_guia_despacho_item", nullable = false, unique = true)
    private GuiaDespachoItem guiaDespachoItem;

    @Column(name = "serial_fiscal", nullable = false)
    private String serialFiscal;

    @Column(name = "precio_unitario", nullable = false, precision = 12, scale = 2)
    private BigDecimal precioUnitario;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public FacturaEmitida getFacturaEmitida() {
        return facturaEmitida;
    }

    public void setFacturaEmitida(FacturaEmitida facturaEmitida) {
        this.facturaEmitida = facturaEmitida;
    }

    public GuiaDespachoItem getGuiaDespachoItem() {
        return guiaDespachoItem;
    }

    public void setGuiaDespachoItem(GuiaDespachoItem guiaDespachoItem) {
        this.guiaDespachoItem = guiaDespachoItem;
    }

    public String getSerialFiscal() {
        return serialFiscal;
    }

    public void setSerialFiscal(String serialFiscal) {
        this.serialFiscal = serialFiscal;
    }

    public BigDecimal getPrecioUnitario() {
        return precioUnitario;
    }

    public void setPrecioUnitario(BigDecimal precioUnitario) {
        this.precioUnitario = precioUnitario;
    }
}
