package org.jitsi.jigasi.transcription;

import java.util.function.*;

public class RecordOnlyTranscriptionService
    extends AbstractTranscriptionService
{
    @Override
    public boolean supportsFragmentTranscription()
    {
        return false;
    }

    @Override
    public void sendSingleRequest(TranscriptionRequest request, Consumer<TranscriptionResult> resultConsumer)
    {
    }

    @Override
    public boolean supportsStreamRecognition()
    {
        return true;
    }

    @Override
    public boolean supportsLanguageRouting()
    {
        return false;
    }

    @Override
    public StreamingRecognitionSession initStreamingSession(Participant participant)
    {
        return new DiscardingSession();
    }

    @Override
    public boolean isConfiguredProperly()
    {
        return true;
    }

    private static class DiscardingSession
        implements StreamingRecognitionSession
    {
        private volatile boolean ended = false;

        @Override
        public void sendRequest(TranscriptionRequest request)
        {
        }

        @Override
        public void end()
        {
            ended = true;
        }

        @Override
        public boolean ended()
        {
            return ended;
        }

        @Override
        public void addTranscriptionListener(TranscriptionListener listener)
        {
        }
    }
}
