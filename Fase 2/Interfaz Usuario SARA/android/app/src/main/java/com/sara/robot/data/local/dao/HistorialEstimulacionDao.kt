package com.sara.robot.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.sara.robot.data.local.entity.HistorialEstimulacionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HistorialEstimulacionDao {
    @Query("SELECT * FROM historial_estimulacion WHERE Paciente_Id_paciente = :pacienteId ORDER BY timestamp DESC")
    fun getHistorialByPaciente(pacienteId: Long): Flow<List<HistorialEstimulacionEntity>>

    @Query("SELECT * FROM historial_estimulacion WHERE Paciente_Id_paciente = :pacienteId ORDER BY timestamp ASC")
    suspend fun getHistorialByPacienteAsc(pacienteId: Long): List<HistorialEstimulacionEntity>

    @Query("SELECT * FROM historial_estimulacion WHERE Paciente_Id_paciente = :pacienteId AND domain_tag = :domainTag ORDER BY timestamp ASC")
    suspend fun getHistorialByPacienteAndDomainAsc(pacienteId: Long, domainTag: String): List<HistorialEstimulacionEntity>

    @Query("SELECT * FROM historial_estimulacion WHERE id_historial = :id")
    suspend fun getHistorialById(id: Long): HistorialEstimulacionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistorial(historial: HistorialEstimulacionEntity): Long

    @Update
    suspend fun updateHistorial(historial: HistorialEstimulacionEntity)

    @Delete
    suspend fun deleteHistorial(historial: HistorialEstimulacionEntity)
}
