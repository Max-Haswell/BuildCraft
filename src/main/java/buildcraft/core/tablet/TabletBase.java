package buildcraft.core.tablet;

import java.util.LinkedList;

import net.minecraft.nbt.NBTTagCompound;

import buildcraft.api.core.BCLog;
import buildcraft.api.tablet.ITablet;
import buildcraft.api.tablet.TabletAPI;
import buildcraft.api.tablet.TabletProgram;
import buildcraft.api.tablet.TabletProgramFactory;

public abstract class TabletBase implements ITablet {

    protected final LinkedList<TabletProgram> programs = new LinkedList<>();

    protected TabletBase() {}

    public void tick(float time) {
        synchronized (programs) {
            TabletProgram program = programs.peekLast();
            if (program != null) {
                program.tick(time);
            }
        }
    }

    @Override
    public int getScreenWidth() {
        return 244;
    }

    @Override
    public int getScreenHeight() {
        return 306;
    }

    protected boolean launchProgramInternal(String name) {
        TabletProgramFactory factory = TabletAPI.getProgram(name);
        if (factory == null) {
            BCLog.logger.error("Tried to launch non-existent tablet program on side CLIENT: " + name);
            return false;
        }
        TabletProgram program = factory.create(this);
        if (program == null) {
            BCLog.logger.error("Factory could not create program on side CLIENT: " + name);
            return false;
        }
        synchronized (programs) {
            programs.add(program);
        }
        return true;
    }

    public abstract void receiveMessage(NBTTagCompound compound);

    protected boolean receiveMessageInternal(NBTTagCompound compound) {
        if (compound.hasKey("__program")) {
            compound.removeTag("__program");
            synchronized (programs) {
                TabletProgram program = programs.peekLast();
                if (program == null) {
                    // A message for a program that is not running any more (or was never launched).
                    return false;
                }
                program.receiveMessage(compound);
            }
            return true;
        } else {
            if (compound.hasKey("programToLaunch")) {
                launchProgramInternal(compound.getString("programToLaunch"));
                return true;
            }
        }
        return false;
    }
}
