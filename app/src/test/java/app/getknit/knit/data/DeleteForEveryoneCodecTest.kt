package app.getknit.knit.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeleteForEveryoneCodecTest {
    @Test
    fun encodeAndDecode_roundTripsTargetMessageId() {
        val wire = DeleteForEveryoneCodec.encode("msg_abc_123")
        assertTrue(DeleteForEveryoneCodec.isDeleteControl(wire))
        assertEquals("msg_abc_123", DeleteForEveryoneCodec.decodeTargetId(wire))
    }

    @Test
    fun plainMessage_isNotTreatedAsDeleteControl() {
        assertFalse(DeleteForEveryoneCodec.isDeleteControl("Hello world"))
        assertNull(DeleteForEveryoneCodec.decodeTargetId("Hello world"))
    }

    @Test
    fun senderOwnership_onlyOriginalSenderCanDeleteForEveryone() {
        assertTrue(DeleteForEveryoneCodec.canDeleteForEveryone("node_a", "node_a"))
        assertFalse(DeleteForEveryoneCodec.canDeleteForEveryone("node_b", "node_a"))
        assertFalse(DeleteForEveryoneCodec.canDeleteForEveryone("", "node_a"))
    }
}
