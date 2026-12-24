package com.example.convoy.repository

import com.example.convoy.model.ConvoyMessage
import com.example.convoy.model.RoadReport
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

object CommunicationRepository {
    private val db: FirebaseDatabase? = try {
        FirebaseDatabase.getInstance()
    } catch (_: Exception) {
        null
    }

    private val _messages = MutableStateFlow<List<ConvoyMessage>>(emptyList())
    val messages: StateFlow<List<ConvoyMessage>> = _messages.asStateFlow()

    private val _roadReports = MutableStateFlow<List<RoadReport>>(emptyList())
    val roadReports: StateFlow<List<RoadReport>> = _roadReports.asStateFlow()

    private var messageListener: ValueEventListener? = null
    private var reportListener: ValueEventListener? = null

    fun observeConvoy(convoyId: String) {
        val database = db ?: return
        messageListener?.let {
            database.reference.child("messages").child(convoyId).removeEventListener(it)
        }
        reportListener?.let {
            database.reference.child("roadReports").child(convoyId).removeEventListener(it)
        }

        messageListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val now = System.currentTimeMillis()
                _messages.value = snapshot.children.mapNotNull {
                    it.getValue(ConvoyMessage::class.java)
                }.filter { it.createdAt <= now }.sortedBy { it.createdAt }
            }
            override fun onCancelled(error: DatabaseError) {}
        }
        reportListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val now = System.currentTimeMillis()
                _roadReports.value = snapshot.children.mapNotNull {
                    it.getValue(RoadReport::class.java)
                }.filter { it.expiresAt > now }.sortedByDescending { it.createdAt }
            }
            override fun onCancelled(error: DatabaseError) {}
        }
        database.reference.child("messages").child(convoyId).limitToLast(100)
            .addValueEventListener(messageListener!!)
        database.reference.child("roadReports").child(convoyId).limitToLast(100)
            .addValueEventListener(reportListener!!)
    }

    fun sendMessage(convoyId: String, senderId: String, senderName: String, text: String) {
        val cleanText = text.trim()
        if (cleanText.isBlank()) return
        val messageId = UUID.randomUUID().toString()
        val message = ConvoyMessage(
            messageId = messageId,
            senderId = senderId,
            senderName = senderName,
            text = cleanText.take(500)
        )
        db?.reference?.child("messages")?.child(convoyId)?.child(messageId)?.setValue(message)
    }

    fun addRoadReport(convoyId: String, report: RoadReport) {
        val reportId = if (report.reportId.isBlank()) UUID.randomUUID().toString() else report.reportId
        db?.reference?.child("roadReports")?.child(convoyId)?.child(reportId)?.setValue(
            report.copy(reportId = reportId)
        )
    }

    fun setPttStatus(convoyId: String, userId: String, username: String, transmitting: Boolean) {
        val ref = db?.reference?.child("ptt")?.child(convoyId)?.child(userId)
        if (transmitting) {
            ref?.setValue(mapOf("username" to username, "updatedAt" to System.currentTimeMillis()))
            ref?.onDisconnect()?.removeValue()
        } else {
            ref?.removeValue()
        }
    }
}
