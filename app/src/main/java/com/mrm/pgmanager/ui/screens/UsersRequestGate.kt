package com.mrm.pgmanager.ui.screens

/** A response belongs to one list generation and one exact query, including pagination. */
internal class UsersRequestGate {
    private var generation = 0L
    fun next(): Long = ++generation
    fun accepts(ticket: Long): Boolean = ticket == generation
}
