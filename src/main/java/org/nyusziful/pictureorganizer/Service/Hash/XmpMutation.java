package org.nyusziful.pictureorganizer.Service.Hash;

import com.adobe.internal.xmp.XMPException;
import com.adobe.internal.xmp.XMPMeta;

/**
 * A caller-supplied edit applied to a file's parsed XMP packet inside
 * {@link XmpStore#update}. The store owns loading, serialising and atomically
 * rewriting the packet; the mutation only touches properties on {@code meta}.
 */
@FunctionalInterface
public interface XmpMutation {
    void apply(XMPMeta meta) throws XMPException;
}
