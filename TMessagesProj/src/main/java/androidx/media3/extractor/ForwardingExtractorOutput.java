package androidx.media3.extractor;

public class ForwardingExtractorOutput implements ExtractorOutput {
    private final ExtractorOutput delegate;

    public ForwardingExtractorOutput(ExtractorOutput delegate) {
        this.delegate = delegate;
    }

    @Override
    public TrackOutput track(int id, int type) {
        return delegate.track(id, type);
    }

    @Override
    public void endTracks() {
        delegate.endTracks();
    }

    @Override
    public void seekMap(SeekMap seekMap) {
        delegate.seekMap(seekMap);
    }
}
