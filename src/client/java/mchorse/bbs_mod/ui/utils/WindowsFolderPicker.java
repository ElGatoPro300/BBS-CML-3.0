package mchorse.bbs_mod.ui.utils;

import java.io.File;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.platform.win32.COM.COMUtils;
import com.sun.jna.platform.win32.COM.Unknown;
import com.sun.jna.platform.win32.Guid;
import com.sun.jna.platform.win32.Ole32;
import com.sun.jna.platform.win32.WTypes;
import com.sun.jna.platform.win32.WinNT.HRESULT;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.win32.StdCallLibrary;

/** Windows Common Item Dialog for files and folders. Call from a dedicated STA thread. */
final class WindowsFolderPicker
{
    private static final String FILE_OPEN_DIALOG = "{DC1C5A9C-E88A-4DDE-A5A1-60F82A20AEF7}";
    private static final String FILE_OPEN_DIALOG_INTERFACE = "{D57C7288-D4AD-4768-BE02-9D969532D960}";
    private static final String SHELL_ITEM_INTERFACE = "{43826D1E-E718-42EE-BC55-A1E261C37BFE}";
    private static final int FOS_PICKFOLDERS = 0x20;
    private static final int FOS_FORCEFILESYSTEM = 0x40;
    private static final int FOS_FILEMUSTEXIST = 0x1000;
    private static final int SIGDN_FILESYSPATH = 0x80058000;
    private static final int CANCELLED = 0x800704C7;
    private static final int SHOW = 3;
    private static final int SET_OPTIONS = 9;
    private static final int GET_OPTIONS = 10;
    private static final int SET_FOLDER = 12;
    private static final int SET_FILE_NAME = 15;
    private static final int SET_TITLE = 17;
    private static final int GET_RESULT = 20;
    private static final int GET_DISPLAY_NAME = 5;

    public static String select(String title, String initialPath, long owner, boolean folders)
    {
        COMUtils.checkRC(Ole32.INSTANCE.CoInitializeEx(Pointer.NULL, Ole32.COINIT_APARTMENTTHREADED));

        try
        {
            ComObject dialog = createDialog();

            try
            {
                configure(dialog, title, initialPath, folders);

                HRESULT result = dialog.call(SHOW, Pointer.createConstant(owner));

                if (result.intValue() == CANCELLED)
                {
                    return null;
                }

                COMUtils.checkRC(result);

                return readSelection(dialog);
            }
            finally
            {
                dialog.Release();
            }
        }
        finally
        {
            Ole32.INSTANCE.CoUninitialize();
        }
    }

    private static ComObject createDialog()
    {
        PointerByReference result = new PointerByReference();

        COMUtils.checkRC(Ole32.INSTANCE.CoCreateInstance(new Guid.CLSID(FILE_OPEN_DIALOG), Pointer.NULL,
            WTypes.CLSCTX_INPROC_SERVER, new Guid.IID(FILE_OPEN_DIALOG_INTERFACE), result));

        return new ComObject(result.getValue());
    }

    private static void configure(ComObject dialog, String title, String initialPath, boolean folders)
    {
        IntByReference options = new IntByReference();

        COMUtils.checkRC(dialog.call(GET_OPTIONS, options));
        int flags = (options.getValue() & ~FOS_PICKFOLDERS) | FOS_FORCEFILESYSTEM;

        flags |= folders ? FOS_PICKFOLDERS : FOS_FILEMUSTEXIST;
        COMUtils.checkRC(dialog.call(SET_OPTIONS, flags));
        COMUtils.checkRC(dialog.call(SET_TITLE, new WString(title)));

        File initial = new File(initialPath).getAbsoluteFile();

        if (!folders && initial.isFile())
        {
            COMUtils.checkRC(dialog.call(SET_FILE_NAME, new WString(initial.getName())));
        }

        while (initial != null && !initial.isDirectory())
        {
            initial = initial.getParentFile();
        }

        if (initial == null)
        {
            return;
        }

        PointerByReference result = new PointerByReference();
        ShellItems shell = Native.load("shell32", ShellItems.class);

        COMUtils.checkRC(shell.SHCreateItemFromParsingName(new WString(initial.getPath()), Pointer.NULL,
            new Guid.IID(SHELL_ITEM_INTERFACE), result));

        ComObject folder = new ComObject(result.getValue());

        try
        {
            COMUtils.checkRC(dialog.call(SET_FOLDER, folder.getPointer()));
        }
        finally
        {
            folder.Release();
        }
    }

    private static String readSelection(ComObject dialog)
    {
        PointerByReference result = new PointerByReference();

        COMUtils.checkRC(dialog.call(GET_RESULT, result));

        ComObject item = new ComObject(result.getValue());
        PointerByReference path = new PointerByReference();

        try
        {
            COMUtils.checkRC(item.call(GET_DISPLAY_NAME, SIGDN_FILESYSPATH, path));

            return path.getValue().getWideString(0);
        }
        finally
        {
            if (path.getValue() != null)
            {
                Ole32.INSTANCE.CoTaskMemFree(path.getValue());
            }

            item.Release();
        }
    }

    private WindowsFolderPicker()
    {}

    private interface ShellItems extends StdCallLibrary
    {
        HRESULT SHCreateItemFromParsingName(WString path, Pointer bindingContext, Guid.GUID iid, PointerByReference item);
    }

    private static final class ComObject extends Unknown
    {
        private ComObject(Pointer pointer)
        {
            super(pointer);
        }

        private HRESULT call(int method, Object... arguments)
        {
            Object[] parameters = new Object[arguments.length + 1];

            parameters[0] = this.getPointer();
            System.arraycopy(arguments, 0, parameters, 1, arguments.length);

            return (HRESULT) this._invokeNativeObject(method, parameters, HRESULT.class);
        }
    }
}
