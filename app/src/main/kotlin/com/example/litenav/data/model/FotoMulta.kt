package com.example.litenav.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "fotomultas")
data class FotoMulta(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val codigoUnico: String,
    val departamento: String,
    val municipio: String,
    val direccion: String,
    val latitud: Double,
    val longitud: Double,
    val velocidadMaxima: Int?,
    val tipoTecnologia: String,
    val tipoInstalacion: String
)
