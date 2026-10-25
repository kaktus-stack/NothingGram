package androidx.media3.extractor;

import java.io.IOException;

public class ForwardingExtractor implements Extractor {
    private final Extractor delegate;

    public ForwardingExtractor(Extractor delegate) {
        this.delegate = delegate;
    }

    public Extractor getDelegate() {
        return delegate;
    }

    @Override
    public Extractor getUnderlyingImplementation() {
        return delegate.getUnderlyingImplementation();
    }

    @Override
    public boolean sniff(ExtractorInput input) throws IOException {
        return delegate.sniff(input);
    }

    @Override
    public void init(ExtractorOutput output) {
        delegate.init(output);
    }

    @Override
    public int read(ExtractorInput input, PositionHolder seekPosition) throws IOException {
        return delegate.read(input, seekPosition);
    }

    @Override
    public void seek(long position, long timeUs) {
        delegate.seek(position, timeUs);
    }

    @Override
    public void release() {
        delegate.release();
    }
}
