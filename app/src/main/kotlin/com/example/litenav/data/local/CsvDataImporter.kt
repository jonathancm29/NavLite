package com.example.litenav.data.local

import android.content.Context
import com.example.litenav.data.model.FotoMulta
import com.opencsv.CSVReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStreamReader

class CsvDataImporter(private val context: Context, private val database: AppDatabase) {

    suspend fun importCsvIfNeeded() = withContext(Dispatchers.IO) {
        val dao = database.fotoMultaDao()
        if (dao.getCount() > 0) return@withContext // Ya importado

        val fotomultas = mutableListOf<FotoMulta>()
        try {
            context.assets.open("ansv-fotodeteccion.csv").use { inputStream ->
                CSVReader(InputStreamReader(inputStream)).use { reader ->
                    // Leer encabezado
                    val header = reader.readNext()
                    
                    var line: Array<String>?
                    while (reader.readNext().also { line = it } != null) {
                        val row = line ?: continue
                        
                        // Basado en el análisis previo del CSV:
                        // Latitud: índice 15, Longitud: índice 16
                        // Municipio: índice 5, Departamento: índice 4
                        // Código Único: índice 2, Velocidad: índice 11
                        // Dirección: índice 7, Tecnología: índice 12, Instalación: índice 13
                        
                        val latStr = row[15].replace(",", ".")
                        val lonStr = row[16].replace(",", ".")
                        
                        val lat = latStr.toDoubleOrNull()
                        val lon = lonStr.toDoubleOrNull()
                        
                        if (lat != null && lon != null) {
                            fotomultas.add(
                                FotoMulta(
                                    codigoUnico = row[2],
                                    departamento = row[4],
                                    municipio = row[5],
                                    direccion = row[7],
                                    latitud = lat,
                                    longitud = lon,
                                    velocidadMaxima = row[11].toIntOrNull(),
                                    tipoTecnologia = row[12],
                                    tipoInstalacion = row[13]
                                )
                            )
                        }
                    }
                }
            }
            if (fotomultas.isNotEmpty()) {
                dao.insertAll(fotomultas)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
