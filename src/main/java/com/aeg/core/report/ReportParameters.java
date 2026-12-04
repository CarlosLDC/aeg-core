package com.aeg.core.report;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "parametros_reporte")
public class ReportParameters {

    @Id
    private Short id;

    @Column(name = "inventario_aduanas", nullable = false)
    private int customsInventory;

    public static ReportParameters defaults() {
        ReportParameters row = new ReportParameters();
        row.id = 1;
        row.customsInventory = 0;
        return row;
    }

    public Short getId() {
        return id;
    }

    public int getCustomsInventory() {
        return customsInventory;
    }

    public void setCustomsInventory(int customsInventory) {
        this.customsInventory = customsInventory;
    }
}
