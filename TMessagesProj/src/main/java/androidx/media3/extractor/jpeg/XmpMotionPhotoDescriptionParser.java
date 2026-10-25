package androidx.media3.extractor.jpeg;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

public final class XmpMotionPhotoDescriptionParser {
    private XmpMotionPhotoDescriptionParser() {}

    public static MotionPhotoDescription parse(String xmpString) {
        if (xmpString == null) return null;
        try {
            XmlPullParserFactory factory = XmlPullParserFactory.newInstance();
            XmlPullParser parser = factory.newPullParser();
            parser.setInput(new StringReader(xmpString));
            int eventType = parser.getEventType();
            List<MotionPhotoDescription.ContainerItem> items = new ArrayList<>();
            long presentationTimestampUs = -1;
            while (eventType != XmlPullParser.END_DOCUMENT) {
                if (eventType == XmlPullParser.START_TAG) {
                    String name = parser.getName();
                    if ("Item".equals(name) || (name != null && name.endsWith(":Item"))) {
                        String mime = parser.getAttributeValue(null, "Item:Mime");
                        if (mime == null) mime = parser.getAttributeValue(null, "mime");
                        String semantic = parser.getAttributeValue(null, "Item:Semantic");
                        if (semantic == null) semantic = parser.getAttributeValue(null, "semantic");
                        String lengthStr = parser.getAttributeValue(null, "Item:Length");
                        if (lengthStr == null) lengthStr = parser.getAttributeValue(null, "length");
                        long length = 0;
                        if (lengthStr != null) {
                            try { length = Long.parseLong(lengthStr); } catch (Exception ignored) {}
                        }
                        if (semantic != null) {
                            items.add(new MotionPhotoDescription.ContainerItem(mime, semantic, length, 0));
                        }
                    }
                }
                eventType = parser.next();
            }
            if (!items.isEmpty()) {
                return new MotionPhotoDescription(presentationTimestampUs, items);
            }
        } catch (Exception ignored) {}
        return null;
    }
}
