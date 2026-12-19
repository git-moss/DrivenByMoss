// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2017-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.bitwig.framework.daw;

import java.text.DecimalFormat;
import java.util.Map;
import java.util.TreeMap;

import com.bitwig.extension.controller.api.Arranger;
import com.bitwig.extension.controller.api.BeatTimeFormatter;
import com.bitwig.extension.controller.api.ControllerHost;
import com.bitwig.extension.controller.api.SettableBeatTimeValue;
import com.bitwig.extension.controller.api.SettableEnumValue;
import com.bitwig.extension.controller.api.TimeSignatureValue;
import com.bitwig.extension.controller.api.Transport;

import de.mossgrabers.bitwig.framework.daw.data.MetronomeVolumeParameterImpl;
import de.mossgrabers.bitwig.framework.daw.data.ParameterImpl;
import de.mossgrabers.bitwig.framework.daw.data.Util;
import de.mossgrabers.framework.controller.valuechanger.IValueChanger;
import de.mossgrabers.framework.daw.IApplication;
import de.mossgrabers.framework.daw.ITransport;
import de.mossgrabers.framework.daw.constants.AutomationMode;
import de.mossgrabers.framework.daw.constants.LaunchQuantization;
import de.mossgrabers.framework.daw.constants.PostRecordingAction;
import de.mossgrabers.framework.daw.constants.TransportConstants;
import de.mossgrabers.framework.parameter.AutomationModeParameter;
import de.mossgrabers.framework.parameter.IParameter;
import de.mossgrabers.framework.utils.StringUtils;


/**
 * Encapsulates the Transport instance.
 *
 * @author Jürgen Moßgraber
 */
public class TransportImpl implements ITransport
{
    /** No pre-roll. */
    private static final String              PREROLL_NONE            = "none";
    /** 1 bar pre-roll. */
    private static final String              PREROLL_1_BAR           = "one_bar";
    /** 2 bar pre-roll. */
    private static final String              PREROLL_2_BARS          = "two_bars";
    /** 4 bar pre-Wroll. */
    private static final String              PREROLL_4_BARS          = "four_bars";

    private static final String              ACTION_JUMP_TO_END      = "jump_to_end_of_arrangement";

    private static final AutomationMode []   AUTOMATION_MODES        =
    {
        AutomationMode.READ,
        AutomationMode.LATCH,
        AutomationMode.TOUCH,
        AutomationMode.WRITE
    };

    private static final BeatTimeFormatter   BEAT_POSITION_FORMATTER = formatAsBeats (1);
    private static final BeatTimeFormatter   BEAT_LENGTH_FORMATTER   = formatAsBeats (0);

    private static final Map<Double, Double> ZOOM_RESOLUTIONS        = new TreeMap<> ();
    static
    {
        ZOOM_RESOLUTIONS.put (Double.valueOf (8.8), Double.valueOf (1.0 / 1));
        ZOOM_RESOLUTIONS.put (Double.valueOf (27.94), Double.valueOf (1.0 / 4));
        ZOOM_RESOLUTIONS.put (Double.valueOf (279.11), Double.valueOf (1.0 / 16));
        ZOOM_RESOLUTIONS.put (Double.valueOf (661.61), Double.valueOf (1.0 / 32));
        ZOOM_RESOLUTIONS.put (Double.valueOf (1176.20), Double.valueOf (1.0 / 64));
        ZOOM_RESOLUTIONS.put (Double.valueOf (2091.03), Double.valueOf (1.0 / 128));
        ZOOM_RESOLUTIONS.put (Double.valueOf (4956.52), Double.valueOf (1.0 / 256));
        ZOOM_RESOLUTIONS.put (Double.valueOf (8811.59), Double.valueOf (1.0 / 512));
        ZOOM_RESOLUTIONS.put (Double.valueOf (20886.75), Double.valueOf (1.0 / 1024));
        ZOOM_RESOLUTIONS.put (Double.valueOf (37132.00), Double.valueOf (1.0 / 2048));
        ZOOM_RESOLUTIONS.put (Double.valueOf (66012.45), Double.valueOf (1.0 / 4096));
        ZOOM_RESOLUTIONS.put (Double.valueOf (156473.96), Double.valueOf (1.0 / 8192));
        ZOOM_RESOLUTIONS.put (Double.valueOf (278175.93), Double.valueOf (1.0 / 16384));
        ZOOM_RESOLUTIONS.put (Double.valueOf (600000), Double.valueOf (1.0 / 32768));
        ZOOM_RESOLUTIONS.put (Double.valueOf (800000), Double.valueOf (1.0 / 65536));
    }

    private final ControllerHost host;
    private final IApplication   application;
    private final IValueChanger  valueChanger;
    private final Transport      transport;

    private final IParameter     crossfadeParameter;
    private final IParameter     metronomeVolumeParameter;
    private final IParameter     automationModeParameter;
    private final Arranger       bwArranger;


    /**
     * Constructor
     *
     * @param host The host
     * @param application The application
     * @param bwArranger The Bitwig arranger
     * @param valueChanger The value changer
     */
    public TransportImpl (final ControllerHost host, final IApplication application, final Arranger bwArranger, final IValueChanger valueChanger)
    {
        this.host = host;
        this.application = application;
        this.valueChanger = valueChanger;
        this.transport = host.createTransport ();
        this.bwArranger = bwArranger;

        this.transport.isPlaying ().markInterested ();
        this.transport.isArrangerRecordEnabled ().markInterested ();
        this.transport.isArrangerOverdubEnabled ().markInterested ();
        this.transport.isClipLauncherAutomationWriteEnabled ().markInterested ();
        this.transport.isClipLauncherOverdubEnabled ().markInterested ();
        this.transport.isArrangerAutomationWriteEnabled ().markInterested ();
        this.transport.automationWriteMode ().markInterested ();
        this.transport.isArrangerLoopEnabled ().markInterested ();
        this.transport.isPunchInEnabled ().markInterested ();
        this.transport.isPunchOutEnabled ().markInterested ();
        this.transport.isMetronomeEnabled ().markInterested ();
        this.transport.isMetronomeTickPlaybackEnabled ().markInterested ();
        this.transport.isMetronomeAudibleDuringPreRoll ().markInterested ();
        this.transport.preRoll ().markInterested ();
        this.transport.getPosition ().markInterested ();
        this.transport.playStartPosition ().markInterested ();
        this.transport.arrangerLoopStart ().markInterested ();
        this.transport.arrangerLoopDuration ().markInterested ();
        this.transport.clipLauncherPostRecordingAction ().markInterested ();
        this.transport.getClipLauncherPostRecordingTimeOffset ().markInterested ();
        this.transport.defaultLaunchQuantization ().markInterested ();
        this.transport.isFillModeActive ().markInterested ();

        this.bwArranger.getHorizontalScrollbarModel ().getContentPerPixel ().markInterested ();

        this.crossfadeParameter = new ParameterImpl (valueChanger, this.transport.crossfade ());
        this.metronomeVolumeParameter = new MetronomeVolumeParameterImpl (valueChanger, this.transport.metronomeVolume ());
        this.automationModeParameter = new AutomationModeParameter (valueChanger, this);
        this.transport.tempo ().markInterested ();

        final TimeSignatureValue ts = this.transport.timeSignature ();
        ts.markInterested ();
        ts.numerator ().markInterested ();
        ts.denominator ().markInterested ();
    }


    /** {@inheritDoc} */
    @Override
    public void enableObservers (final boolean enable)
    {
        Util.setIsSubscribed (this.transport.isPlaying (), enable);
        Util.setIsSubscribed (this.transport.isArrangerRecordEnabled (), enable);
        Util.setIsSubscribed (this.transport.isArrangerOverdubEnabled (), enable);
        Util.setIsSubscribed (this.transport.isClipLauncherAutomationWriteEnabled (), enable);
        Util.setIsSubscribed (this.transport.isClipLauncherOverdubEnabled (), enable);
        Util.setIsSubscribed (this.transport.isArrangerAutomationWriteEnabled (), enable);
        Util.setIsSubscribed (this.transport.automationWriteMode (), enable);
        Util.setIsSubscribed (this.transport.isArrangerLoopEnabled (), enable);
        Util.setIsSubscribed (this.transport.isPunchInEnabled (), enable);
        Util.setIsSubscribed (this.transport.isPunchOutEnabled (), enable);
        Util.setIsSubscribed (this.transport.isMetronomeEnabled (), enable);
        Util.setIsSubscribed (this.transport.isMetronomeTickPlaybackEnabled (), enable);
        Util.setIsSubscribed (this.transport.isMetronomeAudibleDuringPreRoll (), enable);
        Util.setIsSubscribed (this.transport.preRoll (), enable);
        Util.setIsSubscribed (this.transport.getPosition (), enable);
        Util.setIsSubscribed (this.transport.playStartPosition (), enable);
        Util.setIsSubscribed (this.transport.arrangerLoopStart (), enable);
        Util.setIsSubscribed (this.transport.arrangerLoopDuration (), enable);
        Util.setIsSubscribed (this.transport.clipLauncherPostRecordingAction (), enable);
        Util.setIsSubscribed (this.transport.getClipLauncherPostRecordingTimeOffset (), enable);
        Util.setIsSubscribed (this.transport.defaultLaunchQuantization (), enable);
        Util.setIsSubscribed (this.transport.isFillModeActive (), enable);
        Util.setIsSubscribed (this.bwArranger.getHorizontalScrollbarModel ().getContentPerPixel (), enable);

        this.crossfadeParameter.enableObservers (enable);
        this.metronomeVolumeParameter.enableObservers (enable);
        Util.setIsSubscribed (this.transport.tempo (), enable);

        final TimeSignatureValue ts = this.transport.timeSignature ();
        Util.setIsSubscribed (ts, enable);
        Util.setIsSubscribed (ts.numerator (), enable);
        Util.setIsSubscribed (ts.denominator (), enable);
    }


    /** {@inheritDoc} */
    @Override
    public void play ()
    {
        this.transport.play ();
    }


    /** {@inheritDoc} */
    @Override
    public boolean isPlaying ()
    {
        return this.transport.isPlaying ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void restart ()
    {
        this.transport.restart ();
    }


    /** {@inheritDoc} */
    @Override
    public void stop ()
    {
        this.transport.stop ();
    }


    /** {@inheritDoc} */
    @Override
    public void stopAndRewind ()
    {
        this.transport.stop ();
        // Delay the position movement to make sure that the playback is really stopped
        this.host.scheduleTask (() -> this.transport.setPosition (0), 100);
    }


    /** {@inheritDoc} */
    @Override
    public void startRecording ()
    {
        this.transport.record ();
    }


    /** {@inheritDoc} */
    @Override
    public boolean isRecording ()
    {
        return this.transport.isArrangerRecordEnabled ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public boolean isArrangerOverdub ()
    {
        return this.transport.isArrangerOverdubEnabled ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void toggleOverdub ()
    {
        this.transport.isArrangerOverdubEnabled ().toggle ();
    }


    /** {@inheritDoc} */
    @Override
    public boolean isLauncherOverdub ()
    {
        return this.transport.isClipLauncherOverdubEnabled ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void setLauncherOverdub (final boolean on)
    {
        this.transport.isClipLauncherOverdubEnabled ().set (on);
    }


    /** {@inheritDoc} */
    @Override
    public void toggleLauncherOverdub ()
    {
        this.transport.isClipLauncherOverdubEnabled ().toggle ();
    }


    /** {@inheritDoc} */
    @Override
    public void setMetronome (final boolean on)
    {
        this.transport.isMetronomeEnabled ().set (on);
    }


    /** {@inheritDoc} */
    @Override
    public boolean isMetronomeOn ()
    {
        return this.transport.isMetronomeEnabled ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void toggleMetronome ()
    {
        this.transport.isMetronomeEnabled ().toggle ();
    }


    /** {@inheritDoc} */
    @Override
    public boolean isMetronomeTicksOn ()
    {
        return this.transport.isMetronomeTickPlaybackEnabled ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void toggleMetronomeTicks ()
    {
        this.transport.isMetronomeTickPlaybackEnabled ().toggle ();
    }


    /** {@inheritDoc} */
    @Override
    public void setMetronomeTicks (final boolean on)
    {
        this.transport.isMetronomeTickPlaybackEnabled ().set (on);
    }


    /** {@inheritDoc} */
    @Override
    public IParameter getMetronomeVolumeParameter ()
    {
        return this.metronomeVolumeParameter;
    }


    /** {@inheritDoc} */
    @Override
    public String getMetronomeVolumeStr ()
    {
        return this.transport.metronomeVolume ().displayedValue ().getLimited (6) + " dB";
    }


    /** {@inheritDoc} */
    @Override
    public int getMetronomeVolume ()
    {
        return this.valueChanger.fromNormalizedValue (this.transport.metronomeVolume ().get ());
    }


    /** {@inheritDoc} */
    @Override
    public void changeMetronomeVolume (final int control)
    {
        this.transport.metronomeVolume ().inc (Double.valueOf (this.valueChanger.calcKnobChange (control)), Integer.valueOf (this.valueChanger.getUpperBound ()));
    }


    /** {@inheritDoc} */
    @Override
    public void setMetronomeVolume (final int value)
    {
        this.transport.metronomeVolume ().set (Integer.valueOf (value), Integer.valueOf (this.valueChanger.getUpperBound ()));
    }


    /** {@inheritDoc} */
    @Override
    public boolean isPrerollMetronomeEnabled ()
    {
        return this.transport.isMetronomeAudibleDuringPreRoll ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void togglePrerollMetronome ()
    {
        this.transport.isMetronomeAudibleDuringPreRoll ().toggle ();
    }


    /** {@inheritDoc} */
    @Override
    public void setLoop (final boolean on)
    {
        this.transport.isArrangerLoopEnabled ().set (on);
    }


    /** {@inheritDoc} */
    @Override
    public void toggleLoop ()
    {
        this.transport.isArrangerLoopEnabled ().toggle ();
    }


    /** {@inheritDoc} */
    @Override
    public boolean isLoop ()
    {
        return this.transport.isArrangerLoopEnabled ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public boolean isWritingClipLauncherAutomation ()
    {
        return this.transport.isClipLauncherAutomationWriteEnabled ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public boolean isWritingArrangerAutomation ()
    {
        return this.transport.isArrangerAutomationWriteEnabled ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public IParameter getAutomationModeParameter ()
    {
        return this.automationModeParameter;
    }


    /** {@inheritDoc} */
    @Override
    public AutomationMode [] getAutomationWriteModes ()
    {
        return AUTOMATION_MODES;
    }


    /** {@inheritDoc} */
    @Override
    public AutomationMode getAutomationWriteMode ()
    {
        if (this.isWritingArrangerAutomation () || this.isWritingClipLauncherAutomation ())
            return AutomationMode.lookup (this.transport.automationWriteMode ().get ());
        return AutomationMode.READ;
    }


    /** {@inheritDoc} */
    @Override
    public void setAutomationWriteMode (final AutomationMode mode)
    {
        switch (mode)
        {
            case TRIM_READ, READ:
                this.transport.isArrangerAutomationWriteEnabled ().set (false);
                this.transport.isClipLauncherAutomationWriteEnabled ().set (false);
                break;

            case WRITE, TOUCH, LATCH, LATCH_PREVIEW:
                this.transport.isArrangerAutomationWriteEnabled ().set (true);
                this.transport.isClipLauncherAutomationWriteEnabled ().set (true);
                final String identifier = mode == AutomationMode.LATCH_PREVIEW ? AutomationMode.LATCH.getIdentifier () : mode.getIdentifier ();
                this.transport.automationWriteMode ().set (identifier);
                break;

            default:
                // Not used
                break;
        }
    }


    /** {@inheritDoc} */
    @Override
    public void toggleWriteArrangerAutomation ()
    {
        this.transport.toggleWriteArrangerAutomation ();
    }


    /** {@inheritDoc} */
    @Override
    public void toggleWriteClipLauncherAutomation ()
    {
        this.transport.toggleWriteClipLauncherAutomation ();
    }


    /** {@inheritDoc} */
    @Override
    public void resetAutomationOverrides ()
    {
        this.transport.resetAutomationOverrides ();
    }


    /** {@inheritDoc} */
    @Override
    public void returnToArrangement ()
    {
        this.transport.returnToArrangement ();
    }


    /** {@inheritDoc} */
    @Override
    public String getPositionText ()
    {
        return this.transport.getPosition ().getFormatted ((beatTime, isAbsolute, timeSignatureNumerator, timeSignatureDenominator, timeSignatureTicks) -> StringUtils.formatTimeLong (this.getTempo (), beatTime, true));
    }


    /** {@inheritDoc} */
    @Override
    public String getBeatText ()
    {
        return this.transport.getPosition ().getFormatted (BEAT_POSITION_FORMATTER);
    }


    /** {@inheritDoc} */
    @Override
    public void setPositionToEnd ()
    {
        this.application.invokeAction (ACTION_JUMP_TO_END);
    }


    /** {@inheritDoc} */
    @Override
    public void setPosition (final double beats)
    {
        this.transport.playStartPosition ().set (beats);
        if (this.transport.isPlaying ().get ())
            this.transport.jumpToPlayStartPosition ();
    }


    /** {@inheritDoc} */
    @Override
    public double getPosition ()
    {
        return this.transport.playStartPosition ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void changePosition (final boolean increase, final boolean slow)
    {
        final double resolution = this.getZoomResolution ();
        final double fraction = this.calcScrollFraction (resolution, slow);
        final double position = Math.round (this.transport.playStartPosition ().get () / fraction) * fraction;
        this.setPosition (increase ? position + fraction : Math.max (position - fraction, 0.0));
    }


    private double calcScrollFraction (final double resolution, final boolean slow)
    {
        return slow ? resolution : resolution * this.getQuartersPerMeasure () * 4;
    }


    /** {@inheritDoc} */
    @Override
    public String getLoopStartBeatText ()
    {
        return this.transport.arrangerLoopStart ().getFormatted (BEAT_POSITION_FORMATTER);
    }


    /** {@inheritDoc} */
    @Override
    public void changeLoopStart (final boolean increase, final boolean slow)
    {
        final double resolution = this.getZoomResolution ();
        final double fraction = this.calcScrollFraction (resolution, slow);
        final SettableBeatTimeValue arrangerLoopStart = this.transport.arrangerLoopStart ();
        final double position = Math.round (arrangerLoopStart.get () / fraction) * fraction;
        arrangerLoopStart.set (increase ? position + fraction : Math.max (position - fraction, 0.0));
    }


    /** {@inheritDoc} */
    @Override
    public void selectLoopStart ()
    {
        final double beats = this.transport.arrangerLoopStart ().get ();
        if (beats >= 0)
            this.transport.setPosition (beats);
    }


    /** {@inheritDoc} */
    @Override
    public double getLoopStart ()
    {
        return this.transport.arrangerLoopStart ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void selectLoopEnd ()
    {
        final double pos = this.transport.arrangerLoopStart ().get ();
        if (pos >= 0)
            this.transport.setPosition (pos + this.transport.arrangerLoopDuration ().get ());
    }


    /** {@inheritDoc} */
    @Override
    public String getLoopLengthBeatText ()
    {
        return this.transport.arrangerLoopDuration ().getFormatted (BEAT_LENGTH_FORMATTER);
    }


    /** {@inheritDoc} */
    @Override
    public void changeLoopLength (final boolean increase, final boolean slow)
    {
        final double resolution = this.getZoomResolution ();
        final double fraction = this.calcScrollFraction (resolution, slow);
        final SettableBeatTimeValue arrangerLoopDuration = this.transport.arrangerLoopDuration ();
        final double position = Math.round (arrangerLoopDuration.get () / fraction) * fraction;
        arrangerLoopDuration.set (increase ? position + fraction : Math.max (position - fraction, 0.0));
    }


    /** {@inheritDoc} */
    @Override
    public double getLoopEnd ()
    {
        return this.getLoopStart () + this.transport.arrangerLoopDuration ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void setPunchIn (final boolean enable)
    {
        this.transport.isPunchInEnabled ().set (enable);
    }


    /** {@inheritDoc} */
    @Override
    public void togglePunchIn ()
    {
        this.transport.isPunchInEnabled ().toggle ();
    }


    /** {@inheritDoc} */
    @Override
    public boolean isPunchInEnabled ()
    {
        return this.transport.isPunchInEnabled ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void setPunchOut (final boolean enable)
    {
        this.transport.isPunchOutEnabled ().set (enable);
    }


    /** {@inheritDoc} */
    @Override
    public void togglePunchOut ()
    {
        this.transport.isPunchOutEnabled ().toggle ();
    }


    /** {@inheritDoc} */
    @Override
    public boolean isPunchOutEnabled ()
    {
        return this.transport.isPunchOutEnabled ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void tapTempo ()
    {
        this.transport.tapTempo ();
    }


    /** {@inheritDoc} */
    @Override
    public void changeTempo (final boolean increase, final boolean slow)
    {
        final double offset = slow ? 0.01 : 1;
        this.transport.tempo ().incRaw (increase ? offset : -offset);
    }


    /** {@inheritDoc} */
    @Override
    public void setTempo (final double tempo)
    {
        this.transport.tempo ().setRaw (tempo);
    }


    /** {@inheritDoc} */
    @Override
    public double getTempo ()
    {
        return this.transport.tempo ().getRaw ();
    }


    /** {@inheritDoc} */
    @Override
    public double getMinimumTempo ()
    {
        return 20.0;
    }


    /** {@inheritDoc} */
    @Override
    public double getMaximumTempo ()
    {
        return 666.0;
    }


    /** {@inheritDoc} */
    @Override
    public String formatTempo (final double tempo)
    {
        return new DecimalFormat ("#.00").format (tempo);
    }


    /** {@inheritDoc} */
    @Override
    public String formatTempoNoFraction (final double tempo)
    {
        return new DecimalFormat ("###").format (tempo);
    }


    /** {@inheritDoc} */
    @Override
    public double scaleTempo (final double tempo, final int maxValue)
    {
        final double v = tempo - TransportConstants.MIN_TEMPO;
        return v * (maxValue - 1) / (TransportConstants.MAX_TEMPO - TransportConstants.MIN_TEMPO);
    }


    /** {@inheritDoc} */
    @Override
    public void setTempoIndication (final boolean isTouched)
    {
        this.transport.tempo ().setIndication (isTouched);
    }


    /** {@inheritDoc} */
    @Override
    public void setCrossfade (final int value)
    {
        this.crossfadeParameter.setValue (value);
    }


    /** {@inheritDoc} */
    @Override
    public IParameter getCrossfadeParameter ()
    {
        return this.crossfadeParameter;
    }


    /** {@inheritDoc} */
    @Override
    public int getCrossfade ()
    {
        return this.crossfadeParameter.getValue ();
    }


    /** {@inheritDoc} */
    @Override
    public void changeCrossfade (final int control)
    {
        this.crossfadeParameter.inc (this.valueChanger.calcKnobChange (control));
    }


    /** {@inheritDoc} */
    @Override
    public int getPrerollMeasures ()
    {
        final String preroll = this.transport.preRoll ().get ();

        switch (preroll)
        {
            case PREROLL_NONE:
                return 0;
            case PREROLL_1_BAR:
                return 1;
            case PREROLL_2_BARS:
                return 2;
            case PREROLL_4_BARS:
                return 4;
            default:
                return 0;
        }
    }


    /** {@inheritDoc} */
    @Override
    public void setPrerollMeasures (final int preroll)
    {
        final SettableEnumValue preRollValue = this.transport.preRoll ();
        switch (preroll)
        {
            case 0:
                preRollValue.set (PREROLL_NONE);
                break;
            case 1:
                preRollValue.set (PREROLL_1_BAR);
                break;
            case 2:
                preRollValue.set (PREROLL_2_BARS);
                break;
            case 4:
                preRollValue.set (PREROLL_4_BARS);
                break;
            default:
                this.host.errorln ("Unknown Preroll length: " + preroll);
                break;
        }
    }


    /** {@inheritDoc} */
    @Override
    public int getNumerator ()
    {
        return this.transport.timeSignature ().numerator ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public int getDenominator ()
    {
        return this.transport.timeSignature ().denominator ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void setTimeSignature (final int numerator, final int denominator)
    {
        final TimeSignatureValue timeSignature = this.transport.timeSignature ();
        timeSignature.numerator ().set (numerator);
        timeSignature.denominator ().set (denominator);
    }


    /** {@inheritDoc} */
    @Override
    public double getQuartersPerMeasure ()
    {
        return 4.0 * this.getNumerator () / this.getDenominator ();
    }


    /** {@inheritDoc} */
    @Override
    public PostRecordingAction getClipLauncherPostRecordingAction ()
    {
        return PostRecordingAction.lookup (this.transport.clipLauncherPostRecordingAction ().get ());
    }


    /** {@inheritDoc} */
    @Override
    public void setClipLauncherPostRecordingAction (final PostRecordingAction action)
    {
        this.transport.clipLauncherPostRecordingAction ().set (action.getIdentifier ());
    }


    /** {@inheritDoc} */
    @Override
    public double getClipLauncherPostRecordingTimeOffset ()
    {
        return this.transport.getClipLauncherPostRecordingTimeOffset ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void setClipLauncherPostRecordingTimeOffset (final double beats)
    {
        this.transport.getClipLauncherPostRecordingTimeOffset ().set (beats);
    }


    /** {@inheritDoc} */
    @Override
    public LaunchQuantization getDefaultLaunchQuantization ()
    {
        return LaunchQuantization.lookup (this.transport.defaultLaunchQuantization ().get ());
    }


    /** {@inheritDoc} */
    @Override
    public void setDefaultLaunchQuantization (final LaunchQuantization launchQuantization)
    {
        this.transport.defaultLaunchQuantization ().set (launchQuantization.getValue ());
    }


    /** {@inheritDoc} */
    @Override
    public boolean isFillModeActive ()
    {
        return this.transport.isFillModeActive ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void setFillModeActive (final boolean isActive)
    {
        this.transport.isFillModeActive ().set (isActive);
    }


    /** {@inheritDoc} */
    @Override
    public void toggleFillModeActive ()
    {
        this.transport.isFillModeActive ().toggle ();
    }


    /**
     * Get the Bitwig transport object.
     *
     * @return The transport object
     */
    public Transport getTransport ()
    {
        return this.transport;
    }


    private static BeatTimeFormatter formatAsBeats (final int offset)
    {
        return (beatTime, isAbsolute, timeSignatureNumerator, timeSignatureDenominator, timeSignatureTicks) -> {
            final double quartersPerMeasure = 4.0 * timeSignatureNumerator / timeSignatureDenominator;
            return StringUtils.formatMeasuresLong (quartersPerMeasure, beatTime, offset, true);
        };
    }


    private double getZoomResolution ()
    {
        final double contentPerPixel = this.bwArranger.getHorizontalScrollbarModel ().getContentPerPixel ().get ();
        final double inverseContentPerPixel = 1 / contentPerPixel;

        for (final Map.Entry<Double, Double> entry: ZOOM_RESOLUTIONS.entrySet ())
        {
            if (inverseContentPerPixel < entry.getKey ().doubleValue ())
                return entry.getValue ().doubleValue ();
        }
        // Use the finest resolution if zoomed in even further
        return 1.0 / 65536;
    }
}