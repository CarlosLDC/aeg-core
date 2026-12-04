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

import com.aeg.core.printer.Printer;

@Entity
@Table(name = "guia_despacho_items")
public class GuiaDespachoItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_guia_despacho", nullable = false)
    private GuiaDespacho guiaDespacho;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_factura_comercial_item", nullable = false)
    private FacturaComercialItem facturaComercialItem;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_impresora", nullable = false)
    private Printer impresora;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = OffsetDateTime.now();
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public GuiaDespacho getGuiaDespacho() {
        return guiaDespacho;
    }

    public void setGuiaDespacho(GuiaDespacho guiaDespacho) {
        this.guiaDespacho = guiaDespacho;
    }

    public FacturaComercialItem getFacturaComercialItem() {
        return facturaComercialItem;
    }

    public void setFacturaComercialItem(FacturaComercialItem facturaComercialItem) {
        this.facturaComercialItem = facturaComercialItem;
    }

    public Printer getImpresora() {
        return impresora;
    }

    public void setImpresora(Printer impresora) {
        this.impresora = impresora;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(OffsetDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
