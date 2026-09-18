package org.jitsi.jigasi.transcription;

import org.junit.jupiter.api.*;

import static org.junit.jupiter.api.Assertions.*;

public class RecordOnlyTranscriptionServiceTest
{
    @Test
    public void loadsByClassNameLikeTranscriptionGateway()
        throws Exception
    {
        Object service = Class.forName("org.jitsi.jigasi.transcription.RecordOnlyTranscriptionService")
            .getDeclaredConstructor()
            .newInstance();

        assertInstanceOf(AbstractTranscriptionService.class, service);
        assertTrue(((TranscriptionService) service).isConfiguredProperly());
        assertTrue(((TranscriptionService) service).supportsStreamRecognition());
    }

    @Test
    public void sessionStaysOpenUntilEnded()
    {
        TranscriptionService.StreamingRecognitionSession session
            = new RecordOnlyTranscriptionService().initStreamingSession(null);

        session.sendRequest(null);
        assertFalse(session.ended());

        session.end();
        assertTrue(session.ended());
    }
}
