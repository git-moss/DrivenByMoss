// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2017-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.bitwig.framework.graphics;

import java.nio.ByteBuffer;

import com.bitwig.extension.api.graphics.Bitmap;
import com.bitwig.extension.api.graphics.FontFace;
import com.bitwig.extension.api.graphics.GraphicsOutput.AntialiasMode;

import de.mossgrabers.framework.graphics.IBitmap;
import de.mossgrabers.framework.graphics.IEncoder;
import de.mossgrabers.framework.graphics.IRenderer;


/**
 * Implementation of a bitmap.
 *
 * @param bitmap The Bitwig bitmap
 * @param fontFace The font to use for drawing texts, null to use the default font
 *
 * @author Jürgen Moßgraber
 */
public record BitmapImpl (Bitmap bitmap, FontFace fontFace) implements IBitmap
{
    /** {@inheritDoc} */
    @Override
    public void setDisplayWindowTitle (final String title)
    {
        this.bitmap.setDisplayWindowTitle (title);
    }


    /** {@inheritDoc} */
    @Override
    public void showDisplayWindow ()
    {
        this.bitmap.showDisplayWindow ();
    }


    /** {@inheritDoc} */
    @Override
    public void render (final boolean enableAntialias, final IRenderer renderer)
    {
        this.bitmap.render (gc -> renderer.render (new GraphicsContextImpl (enableAntialias ? AntialiasMode.BEST : AntialiasMode.OFF, this.fontFace, gc)));
    }


    /** {@inheritDoc} */
    @Override
    public void encode (final IEncoder encoder)
    {
        final ByteBuffer imageBuffer = this.bitmap.getMemoryBlock ().createByteBuffer ();
        encoder.encode (imageBuffer, this.bitmap.getWidth (), this.bitmap.getHeight ());
    }
}
