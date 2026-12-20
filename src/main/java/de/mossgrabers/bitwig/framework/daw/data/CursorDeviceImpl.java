// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2017-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.bitwig.framework.daw.data;

import com.bitwig.extension.controller.api.CursorDeviceSlot;
import com.bitwig.extension.controller.api.Device;
import com.bitwig.extension.controller.api.DeviceBank;
import com.bitwig.extension.controller.api.PinnableCursorDevice;

import de.mossgrabers.bitwig.framework.daw.data.bank.DeviceBankImpl;
import de.mossgrabers.framework.controller.valuechanger.IValueChanger;
import de.mossgrabers.framework.daw.IHost;
import de.mossgrabers.framework.daw.ModelSetup;
import de.mossgrabers.framework.daw.data.ICursorDevice;
import de.mossgrabers.framework.daw.data.bank.IDeviceBank;


/**
 * Proxy to the Bitwig Cursor device.
 *
 * @author Jürgen Moßgraber
 */
public class CursorDeviceImpl extends SpecificDeviceImpl implements ICursorDevice
{
    private static final int           NUM_DEVICES_LARGE_BANK = 100;

    private final PinnableCursorDevice cursorDevice;
    private final IDeviceBank          deviceBank;
    private final DeviceBank           largeDeviceBank;
    private final CursorDeviceSlot     cursorSlot;
    private final DeviceBank           cursorSlotDeviceBank;


    /**
     * Constructor.
     *
     * @param host The host
     * @param valueChanger The value changer
     * @param cursorDevice The cursor device
     * @param modelSetup The model setup
     */
    public CursorDeviceImpl (final IHost host, final IValueChanger valueChanger, final PinnableCursorDevice cursorDevice, final ModelSetup modelSetup)
    {
        super (host, valueChanger, cursorDevice, modelSetup);

        this.cursorDevice = cursorDevice;
        this.largeDeviceBank = cursorDevice.channel ().createDeviceBank (NUM_DEVICES_LARGE_BANK);

        // The API declares the cursor slot only as a DeviceSlot but the object is a
        // CursorDeviceSlot, which is required to select a slot chain without entering it. The
        // device bank of the slot chain shows if it is empty
        this.cursorSlot = (CursorDeviceSlot) cursorDevice.getCursorSlot ();
        this.cursorSlot.name ().markInterested ();
        this.cursorSlotDeviceBank = this.cursorSlot.createDeviceBank (1);
        this.cursorSlotDeviceBank.itemCount ().markInterested ();

        final int numDevicesInBank = modelSetup.getNumDevicesInBank ();
        final int checkedNumDevices = numDevicesInBank >= 0 ? numDevicesInBank : 8;

        this.cursorDevice.hasPrevious ().markInterested ();
        this.cursorDevice.hasNext ().markInterested ();
        this.cursorDevice.isPinned ().markInterested ();

        // Monitor the sibling devices of the cursor device
        final DeviceBank siblings = checkedNumDevices > 0 ? this.cursorDevice.createSiblingsDeviceBank (checkedNumDevices) : null;
        this.deviceBank = new DeviceBankImpl (host, valueChanger, this, siblings, checkedNumDevices);
    }


    /** {@inheritDoc} */
    @Override
    public void enableObservers (final boolean enable)
    {
        super.enableObservers (enable);

        Util.setIsSubscribed (this.cursorDevice.hasPrevious (), enable);
        Util.setIsSubscribed (this.cursorDevice.hasNext (), enable);
        Util.setIsSubscribed (this.cursorDevice.isPinned (), enable);
        Util.setIsSubscribed (this.cursorSlot.name (), enable);
        Util.setIsSubscribed (this.cursorSlotDeviceBank.itemCount (), enable);

        this.deviceBank.enableObservers (enable);
    }


    /** {@inheritDoc} */
    @Override
    public int getIndex ()
    {
        return this.getPosition () % this.deviceBank.getPageSize ();
    }


    /** {@inheritDoc} */
    @Override
    public boolean isPinned ()
    {
        return this.cursorDevice.isPinned ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public boolean canSelectPrevious ()
    {
        return this.cursorDevice.hasPrevious ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public boolean canSelectNext ()
    {
        return this.cursorDevice.hasNext ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void selectPrevious ()
    {
        final int position = this.getPosition ();
        final boolean moveBank = position > 0 && this.getIndex () == 0;
        this.cursorDevice.selectPrevious ();
        // Only scroll the bank, selecting the previous page would select its first device
        if (moveBank)
            this.deviceBank.scrollTo (position - this.deviceBank.getPageSize ());
    }


    /** {@inheritDoc} */
    @Override
    public void selectNext ()
    {
        final boolean moveBank = this.getIndex () == this.getDeviceBank ().getPageSize () - 1;
        this.cursorDevice.selectNext ();
        if (moveBank)
            this.deviceBank.selectNextPage ();
    }


    /** {@inheritDoc} */
    @Override
    public void togglePinned ()
    {
        this.cursorDevice.isPinned ().toggle ();
    }


    /** {@inheritDoc} */
    @Override
    public void setPinned (final boolean isPinned)
    {
        this.cursorDevice.isPinned ().set (isPinned);
    }


    /** {@inheritDoc} */
    @Override
    public IDeviceBank getDeviceBank ()
    {
        return this.deviceBank;
    }


    /** {@inheritDoc} */
    @Override
    public void selectParent ()
    {
        this.cursorDevice.selectParent ();
    }


    /** {@inheritDoc} */
    @Override
    public void selectChannel ()
    {
        this.cursorDevice.channel ().selectInEditor ();
    }


    /** {@inheritDoc} */
    @Override
    public void swapWithPrevious ()
    {
        final int position = this.getPosition ();
        if (position == 0)
            return;
        final Device prevDevice = this.largeDeviceBank.getItemAt (position - 1);
        this.device.afterDeviceInsertionPoint ().moveDevices (prevDevice);
        prevDevice.selectInEditor ();
    }


    /** {@inheritDoc} */
    @Override
    public void swapWithNext ()
    {
        final int position = this.getPosition ();
        if (position >= NUM_DEVICES_LARGE_BANK - 1)
            return;
        final Device nextDevice = this.largeDeviceBank.getItemAt (position + 1);
        this.device.beforeDeviceInsertionPoint ().moveDevices (nextDevice);
        nextDevice.selectInEditor ();
    }


    /** {@inheritDoc} */
    @Override
    public String [] getSlotChains ()
    {
        return this.cursorDevice.slotNames ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void selectSlotChain (final String slotChainName)
    {
        this.cursorDevice.selectFirstInSlot (slotChainName);
    }


    /** {@inheritDoc} */
    @Override
    public String getSelectedSlotChain ()
    {
        return this.cursorSlot.name ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void setSelectedSlotChain (final String slotChainName)
    {
        this.cursorSlot.selectSlot (slotChainName);
    }


    /** {@inheritDoc} */
    @Override
    public boolean isSelectedSlotChainEmpty ()
    {
        return this.cursorSlotDeviceBank.itemCount ().get () == 0;
    }


    /**
     * Get the Bitwig cursor slot, the selected slot chain of the cursor device.
     *
     * @return The cursor slot
     */
    public CursorDeviceSlot getCursorSlot ()
    {
        return this.cursorSlot;
    }


    /**
     * Get the Bitwig cursor device.
     *
     * @return The cursor device
     */
    public PinnableCursorDevice getCursorDevice ()
    {
        return this.cursorDevice;
    }
}