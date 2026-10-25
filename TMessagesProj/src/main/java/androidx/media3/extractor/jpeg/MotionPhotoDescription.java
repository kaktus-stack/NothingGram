package androidx.media3.extractor.jpeg;

import java.util.ArrayList;
import java.util.List;

public final class MotionPhotoDescription {
    public final long photoPresentationTimestampUs;
    public final List<ContainerItem> items;

    public MotionPhotoDescription(long photoPresentationTimestampUs, List<ContainerItem> items) {
        this.photoPresentationTimestampUs = photoPresentationTimestampUs;
        this.items = items;
    }

    public static final class ContainerItem {
        public final String mime;
        public final String semantic;
        public final long length;
        public final long padding;

        public ContainerItem(String mime, String semantic, long length, long padding) {
            this.mime = mime;
            this.semantic = semantic;
            this.length = length;
            this.padding = padding;
        }
    }
}
