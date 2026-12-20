// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2017-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.controller.oxi.one.view;

import de.mossgrabers.controller.oxi.one.OxiOneConfiguration;
import de.mossgrabers.controller.oxi.one.controller.OxiOneControlSurface;
import de.mossgrabers.controller.oxi.one.mode.OxiOneGeneratorMode;
import de.mossgrabers.framework.controller.ButtonID;
import de.mossgrabers.framework.daw.IModel;
import de.mossgrabers.framework.daw.clip.INoteClip;
import de.mossgrabers.framework.daw.clip.IStepInfo;
import de.mossgrabers.framework.daw.clip.NoteOccurrenceType;
import de.mossgrabers.framework.daw.clip.NotePosition;
import de.mossgrabers.framework.daw.clip.StepState;
import de.mossgrabers.framework.daw.constants.Resolution;
import de.mossgrabers.framework.featuregroup.ModeManager;
import de.mossgrabers.framework.mode.Modes;
import de.mossgrabers.framework.utils.ButtonEvent;
import de.mossgrabers.framework.utils.NoteGenerator;
import de.mossgrabers.framework.view.Views;
import de.mossgrabers.framework.view.sequencer.AbstractNoteSequencerView;


/**
 * The Sequencer view.
 *
 * @author Jürgen Moßgraber
 */
public class OxiOneSequencerView extends AbstractNoteSequencerView<OxiOneControlSurface, OxiOneConfiguration>
{
    private final ModeManager modeManager;


    /**
     * Constructor.
     *
     * @param surface The surface
     * @param model The model
     */
    public OxiOneSequencerView (final OxiOneControlSurface surface, final IModel model)
    {
        super (Views.NAME_SEQUENCER, surface, model, 16, 8, true);

        this.numDisplayRows = 8;
        this.modeManager = this.surface.getModeManager ();
    }


    /** {@inheritDoc} */
    @Override
    public void onGridNote (final int note, final int velocity)
    {
        if (this.modeManager.isActive (Modes.GENERATOR))
        {
            if (velocity > 0)
            {
                final OxiOneGeneratorMode generatorMode = (OxiOneGeneratorMode) this.modeManager.get (Modes.GENERATOR);
                final int pulse = generatorMode.getPulse ();
                final int rotation = generatorMode.getRotation ();
                final double density = generatorMode.getDensity ();
                final INoteClip clip = this.getClip ();
                final int length = Math.min (generatorMode.getLength (), clip.getNumSteps ());
                final boolean [] euclideanPattern = NoteGenerator.generateEuclideanPattern (pulse, length, rotation, density);

                final int index = note - this.surface.getPadGrid ().getStartNote ();
                final int x = index % this.numDisplayCols;
                final int y = index / this.numDisplayCols;
                final int mappedY = this.keyManager.map (y);
                final NotePosition notePosition = new NotePosition (this.configuration.getMidiEditChannel (), x, mappedY);

                for (int step = 0; step < euclideanPattern.length; step++)
                {
                    notePosition.setStep (step);
                    if (euclideanPattern[step])
                        clip.setStep (notePosition, 127, clip.getStepLength ());
                    else
                        clip.clearStep (notePosition);
                }
            }

            return;
        }

        // Set loop start and end
        final boolean init = this.surface.isPressed (ButtonID.PUNCH_IN);
        final boolean end = this.surface.isPressed (ButtonID.PUNCH_OUT);
        if (init || end)
        {
            if (velocity == 0)
            {
                final INoteClip clip = this.getClip ();
                final double lengthOfOnePage = this.getLengthOfOnePage (this.numDisplayCols);
                final double offset = clip.getEditPage () * lengthOfOnePage;
                final int index = note - this.surface.getPadGrid ().getStartNote ();
                final int x = index % this.numDisplayCols;
                final double lengthOfOnePad = Resolution.getValueAt (this.getResolutionIndex ());
                final double pos = offset + x * lengthOfOnePad;
                final double newStart = init ? pos : clip.getLoopStart ();
                final double newLength = end ? Math.max (pos - newStart + lengthOfOnePad, lengthOfOnePad) : clip.getLoopLength ();
                clip.setLoopStart (newStart);
                clip.setLoopLength (newLength);
                clip.setPlayRange (newStart, newStart + newLength);
            }
            return;
        }

        super.onGridNote (note, velocity);
    }


    /** {@inheritDoc} */
    @Override
    public void onGridNoteLongPress (final int note)
    {
        if (!this.isActive ())
            return;

        final int index = note - this.surface.getPadGrid ().getStartNote ();
        this.surface.getButton (ButtonID.get (ButtonID.PAD1, index)).setConsumed ();

        final int y = index / this.numDisplayCols;
        final int x = index % this.numDisplayCols;
        final int mappedY = this.keyManager.map (y);

        final NotePosition notePosition = new NotePosition (this.configuration.getMidiEditChannel (), x, mappedY);
        this.editNote (this.getClip (), notePosition, false);
    }


    /** {@inheritDoc} */
    @Override
    public void onButton (final ButtonID buttonID, final ButtonEvent event, final int velocity)
    {
        if (ButtonID.isSceneButton (buttonID))
            this.onSceneButton (buttonID, event);
    }


    /** {@inheritDoc} */
    @Override
    protected boolean handleSequencerAreaButtonCombinations (final INoteClip clip, final NotePosition notePosition, final int row, final int velocity)
    {
        if (this.surface.isPressed (ButtonID.REPEAT) || this.surface.isPressed (ButtonID.ACCENT))
        {
            if (velocity > 0)
                this.handleSequencerAreaRepeatOperator (clip, notePosition, velocity, this.surface.isPressed (ButtonID.REPEAT));
            return true;
        }

        if (this.isButtonCombination (ButtonID.GROOVE))
        {
            if (velocity > 0)
            {
                final IStepInfo step = clip.getStep (notePosition);
                if (step.getState () != StepState.START)
                    return true;
                switch (step.getOccurrence ())
                {
                    case FILL:
                        clip.setStepOccurrence (notePosition, NoteOccurrenceType.NOT_FILL);
                        this.surface.getDisplay ().notify ("Not Fill");
                        break;
                    case NOT_FILL:
                        clip.setStepOccurrence (notePosition, NoteOccurrenceType.ALWAYS);
                        this.surface.getDisplay ().notify ("Always");
                        break;
                    default:
                        clip.setStepOccurrence (notePosition, NoteOccurrenceType.FILL);
                        this.surface.getDisplay ().notify ("Fill");
                        break;
                }
            }
            return true;
        }

        return super.handleSequencerAreaButtonCombinations (clip, notePosition, row, velocity);
    }
}