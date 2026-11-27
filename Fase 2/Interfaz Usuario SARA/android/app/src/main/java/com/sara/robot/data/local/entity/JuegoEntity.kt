package com.sara.robot.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "juegos")
data class JuegoEntity(
    @PrimaryKey(autoGenerate = false)
    val id_juego: Long = 0,       // NUMERIC (10) -> Primary Key (1..5)
    val nombre: String = "",      // Nombre del minijuego
    val domain_tag: String = "",  // Dominio cognitivo (SEMANTIC, DEDUCTIVE, PROCESSING, VERBAL, TEMPORAL)
    val descripcion: String       // VARCHAR2 (210)
)
