package de.mossgrabers.controller.ni.maschine.mk3.command.continuous;

import java.util.Optional;

import de.mossgrabers.controller.ni.maschine.Maschine;
import de.mossgrabers.controller.ni.maschine.mk3.MaschineConfiguration;
import de.mossgrabers.controller.ni.maschine.mk3.controller.MaschineControlSurface;
import de.mossgrabers.framework.command.continuous.KnobRowModeCommand;
import de.mossgrabers.framework.controller.ButtonID;
import de.mossgrabers.framework.controller.valuechanger.IValueChanger;
import de.mossgrabers.framework.daw.IModel;
import de.mossgrabers.framework.daw.data.ITrack;
import de.mossgrabers.framework.daw.data.bank.IBank;
import de.mossgrabers.framework.parameter.IFocusedParameter;


/**
 * Command to delegate the moves of a knob/fader row to the active mode. Special handling for button
 * combinations of Scene, Pattern, Select, ...
 *
 * @author Jürgen Moßgraber
 */
public class MainKnobRowModeCommand extends KnobRowModeCommand<MaschineControlSurface, MaschineConfiguration>
{
    private static final long   SLOW_TURN_NANOS        = 250_000_000L;
    private static final long   MEDIUM_TURN_NANOS      = 120_000_000L;
    private static final long   FAST_TURN_NANOS        = 60_000_000L;
    private static final int [][] ACCELERATION_MULTIPLIERS =
    {
        { 1, 1, 1, 1 },
        { 1, 1, 2, 3 },
        { 1, 2, 4, 6 },
        { 1, 3, 5, 8 },
        { 1, 3, 6, 10 }
    };

    private boolean       controlLastParamActive = false;
    private final boolean accelerationEnabled;
    private long          lastKnobMoveTime;


    /**
     * Constructor.
     *
     * @param model The model
     * @param surface The surface
     */
    public MainKnobRowModeCommand (final IModel model, final MaschineControlSurface surface)
    {
        this (-1, model, surface);
    }


    /**
     * Constructor.
     *
     * @param index The index of the knob, or -1 for the main encoder
     * @param model The model
     * @param surface The surface
     */
    public MainKnobRowModeCommand (final int index, final IModel model, final MaschineControlSurface surface)
    {
        super (index, model, surface);
        this.accelerationEnabled = surface.getMaschine () == Maschine.PLUS;
    }


    /**
     * Dis-/enable controlling the last touched/clicked parameter.
     */
    public void toggleControlLastParamActive ()
    {
        this.controlLastParamActive = !this.controlLastParamActive;
    }


    /**
     * De-/activate controlling the last touched/clicked parameter .
     *
     * @param active True to activate
     */
    public void setControlLastParamActive (final boolean active)
    {
        this.controlLastParamActive = active;
    }


    /**
     * Is controlling the last touched/clicked parameter active?
     *
     * @return True if active
     */
    public boolean isControlLastParamActive ()
    {
        return this.controlLastParamActive;
    }


    /** {@inheritDoc} */
    @Override
    public void execute (final int value)
    {
        final IValueChanger valueChanger = this.model.getValueChanger ();

        // Control the last touched/clicked parameter
        if (this.controlLastParamActive)
        {
            final Optional<IFocusedParameter> parameterOpt = this.model.getFocusedParameter ();
            if (parameterOpt.isPresent () && parameterOpt.get ().doesExist ())
            {
                final double increment = valueChanger.calcKnobChange (this.accelerate (value));
                parameterOpt.get ().inc (increment);
            }
            return;
        }

        if (this.surface.isPressed (ButtonID.SCENE1))
        {
            this.switchPage (ButtonID.SCENE1, this.model.getSceneBank (), value);
            return;
        }

        if (this.surface.isPressed (ButtonID.CLIP))
        {
            final Optional<ITrack> selectedTrack = this.model.getCurrentTrackBank ().getSelectedItem ();
            if (selectedTrack.isPresent ())
                this.switchPage (ButtonID.CLIP, selectedTrack.get ().getSlotBank (), value);
            return;
        }

        if (this.surface.isPressed (ButtonID.TRACK))
        {
            this.switchPage (ButtonID.TRACK, this.model.getCurrentTrackBank (), value);
            return;
        }

        if (this.surface.isPressed (ButtonID.SOLO))
        {
            this.switchPage (ButtonID.SOLO, this.model.getCurrentTrackBank (), value);
            return;
        }

        if (this.surface.isPressed (ButtonID.MUTE))
        {
            this.switchPage (ButtonID.MUTE, this.model.getCurrentTrackBank (), value);
            return;
        }

        if (this.surface.isPressed (ButtonID.ACCENT))
        {
            final int speed = valueChanger.decode (value);
            this.surface.setTriggerConsumed (ButtonID.ACCENT);

            final MaschineConfiguration configuration = this.surface.getConfiguration ();
            final int v = Math.clamp (configuration.getFixedAccentValue () + (long) speed, 1, 127);
            configuration.setFixedAccentValue (v);
            this.surface.getDisplay ().notify ("Fixed Accent: " + v);
            return;
        }

        super.execute (this.accelerate (value));
    }


    private int accelerate (final int value)
    {
        if (!this.accelerationEnabled)
            return value;

        final int acceleration = this.surface.getConfiguration ().getEncoderAcceleration ();
        if (acceleration == 0)
        {
            this.lastKnobMoveTime = 0;
            return value;
        }

        final long now = System.nanoTime ();
        final long elapsed = this.lastKnobMoveTime == 0 ? Long.MAX_VALUE : now - this.lastKnobMoveTime;
        this.lastKnobMoveTime = now;

        final int speedTier;
        if (elapsed < FAST_TURN_NANOS)
            speedTier = 3;
        else if (elapsed < MEDIUM_TURN_NANOS)
            speedTier = 2;
        else if (elapsed < SLOW_TURN_NANOS)
            speedTier = 1;
        else
            speedTier = 0;
        final int multiplier = ACCELERATION_MULTIPLIERS[acceleration][speedTier];
        if (multiplier == 1)
            return value;

        final IValueChanger valueChanger = this.model.getValueChanger ();
        final int speed = Math.clamp (valueChanger.decode (value) * multiplier, -64, 63);
        return valueChanger.encode (speed);
    }


    private void switchPage (final ButtonID buttonID, final IBank<?> bank, final int value)
    {
        final int speed = this.model.getValueChanger ().decode (value);
        this.surface.setTriggerConsumed (buttonID);
        if (speed < 0)
            bank.selectPreviousPage ();
        else
            bank.selectNextPage ();
    }
}
