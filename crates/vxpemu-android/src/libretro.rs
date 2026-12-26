//! Thin libretro frontend loaded from the existing VxpEmu core shared object.
//!
//! No emulator instruction or API implementation lives here. The Android
//! application supplies libretro callbacks for video, input, core options and
//! save states; the already-built `libvxpemu.so` remains the emulator.

use std::collections::HashMap;
use std::ffi::{c_char, c_int, c_void, CStr, CString};
use std::path::Path;
use std::ptr;
use std::sync::{Mutex, MutexGuard, OnceLock};

const RTLD_NOW: c_int = 2;
const RETRO_PIXEL_FORMAT_RGB565: u32 = 2;
const RETRO_DEVICE_JOYPAD: u32 = 1;
const RETRO_DEVICE_KEYBOARD: u32 = 3;
const RETRO_DEVICE_ANALOG: u32 = 5;
const RETRO_DEVICE_POINTER: u32 = 6;
const RETRO_ANALOG_X: u32 = 0;
const RETRO_ANALOG_Y: u32 = 1;
const RETRO_POINTER_X: u32 = 0;
const RETRO_POINTER_Y: u32 = 1;
const RETRO_POINTER_PRESSED: u32 = 2;

const ENV_SET_PERFORMANCE_LEVEL: u32 = 3;
const ENV_SET_PIXEL_FORMAT: u32 = 10;
const ENV_SET_INPUT_DESCRIPTORS: u32 = 11;
const ENV_GET_VARIABLE: u32 = 15;
const ENV_SET_VARIABLES: u32 = 16;
const ENV_GET_VARIABLE_UPDATE: u32 = 17;
const ENV_GET_SAVE_DIRECTORY: u32 = 31;
const ENV_SET_GEOMETRY: u32 = 37;
const ENV_GET_HOST_ORIENTATION: u32 = 0x2_0000 | 1;

#[link(name = "dl")]
extern "C" {
    fn dlopen(filename: *const c_char, flags: c_int) -> *mut c_void;
    fn dlsym(handle: *mut c_void, symbol: *const c_char) -> *mut c_void;
    fn dlerror() -> *const c_char;
}

type EnvironmentCallback = unsafe extern "C" fn(u32, *mut c_void) -> bool;
type VideoRefreshCallback = unsafe extern "C" fn(*const c_void, u32, u32, usize);
type AudioSampleCallback = unsafe extern "C" fn(i16, i16);
type AudioSampleBatchCallback = unsafe extern "C" fn(*const i16, usize) -> usize;
type InputPollCallback = unsafe extern "C" fn();
type InputStateCallback = unsafe extern "C" fn(u32, u32, u32, u32) -> i16;

#[repr(C)]
struct RetroVariable {
    key: *const c_char,
    value: *mut c_char,
}

#[repr(C)]
struct RetroSystemInfo {
    library_name: *const c_char,
    library_version: *const c_char,
    valid_extensions: *const c_char,
    need_fullpath: bool,
    block_extract: bool,
}

#[repr(C)]
struct RetroGameInfo {
    path: *const c_char,
    data: *const c_void,
    size: usize,
    meta: *const c_char,
}

#[allow(clippy::too_many_arguments)]
struct CoreApi {
    // Keep the handle as an integer so the engine can be stored in a static
    // Mutex on every Rust target. The handle is never closed while the core
    // is in use; process teardown is handled by Android.
    _handle: usize,
    set_environment: unsafe extern "C" fn(Option<EnvironmentCallback>),
    set_video_refresh: unsafe extern "C" fn(Option<VideoRefreshCallback>),
    set_audio_sample: unsafe extern "C" fn(Option<AudioSampleCallback>),
    set_audio_sample_batch: unsafe extern "C" fn(Option<AudioSampleBatchCallback>),
    set_input_poll: unsafe extern "C" fn(Option<InputPollCallback>),
    set_input_state: unsafe extern "C" fn(Option<InputStateCallback>),
    init: unsafe extern "C" fn(),
    deinit: unsafe extern "C" fn(),
    get_system_info: unsafe extern "C" fn(*mut RetroSystemInfo),
    load_game: unsafe extern "C" fn(*const RetroGameInfo) -> bool,
    unload_game: unsafe extern "C" fn(),
    run: unsafe extern "C" fn(),
    reset: unsafe extern "C" fn(),
    serialize_size: unsafe extern "C" fn() -> usize,
    serialize: unsafe extern "C" fn(*mut c_void, usize) -> bool,
    unserialize: unsafe extern "C" fn(*const c_void, usize) -> bool,
}

impl CoreApi {
    fn load(directory: &str) -> Result<Self, String> {
        let library = Path::new(directory).join("libvxpemu.so");
        let library_c = CString::new(library.to_string_lossy().as_bytes())
            .map_err(|_| "The native library path contains a NUL byte".to_owned())?;
        let handle = unsafe { dlopen(library_c.as_ptr(), RTLD_NOW) };
        if handle.is_null() {
            return Err(format!(
                "Unable to load {}: {}",
                library.display(),
                dynamic_loader_error()
            ));
        }

        macro_rules! required {
            ($name:literal, $ty:ty) => {{
                let name = CString::new($name).expect("static symbol name");
                let pointer = unsafe { dlsym(handle, name.as_ptr()) };
                if pointer.is_null() {
                    return Err(format!(
                        "The VxpEmu core does not export {}: {}",
                        $name,
                        dynamic_loader_error()
                    ));
                }
                unsafe { std::mem::transmute::<*mut c_void, $ty>(pointer) }
            }};
        }

        Ok(Self {
            _handle: handle as usize,
            set_environment: required!("retro_set_environment", unsafe extern "C" fn(Option<EnvironmentCallback>)),
            set_video_refresh: required!("retro_set_video_refresh", unsafe extern "C" fn(Option<VideoRefreshCallback>)),
            set_audio_sample: required!("retro_set_audio_sample", unsafe extern "C" fn(Option<AudioSampleCallback>)),
            set_audio_sample_batch: required!("retro_set_audio_sample_batch", unsafe extern "C" fn(Option<AudioSampleBatchCallback>)),
            set_input_poll: required!("retro_set_input_poll", unsafe extern "C" fn(Option<InputPollCallback>)),
            set_input_state: required!("retro_set_input_state", unsafe extern "C" fn(Option<InputStateCallback>)),
            init: required!("retro_init", unsafe extern "C" fn()),
            deinit: required!("retro_deinit", unsafe extern "C" fn()),
            get_system_info: required!("retro_get_system_info", unsafe extern "C" fn(*mut RetroSystemInfo)),
            load_game: required!("retro_load_game", unsafe extern "C" fn(*const RetroGameInfo) -> bool),
            unload_game: required!("retro_unload_game", unsafe extern "C" fn()),
            run: required!("retro_run", unsafe extern "C" fn()),
            reset: required!("retro_reset", unsafe extern "C" fn()),
            serialize_size: required!("retro_serialize_size", unsafe extern "C" fn() -> usize),
            serialize: required!("retro_serialize", unsafe extern "C" fn(*mut c_void, usize) -> bool),
            unserialize: required!("retro_unserialize", unsafe extern "C" fn(*const c_void, usize) -> bool),
        })
    }

    /// Reset the core between games so a previous game's save directory or
    /// core option cannot leak into the next one.
    unsafe fn reset_and_register_callbacks(&self) {
        (self.deinit)();
        (self.set_environment)(Some(environment_callback));
        (self.set_video_refresh)(Some(video_refresh_callback));
        (self.set_audio_sample)(Some(audio_sample_callback));
        (self.set_audio_sample_batch)(Some(audio_sample_batch_callback));
        (self.set_input_poll)(Some(input_poll_callback));
        (self.set_input_state)(Some(input_state_callback));
        (self.init)();
    }

    fn system_info(&self) -> String {
        let mut info = RetroSystemInfo {
            library_name: ptr::null(),
            library_version: ptr::null(),
            valid_extensions: ptr::null(),
            need_fullpath: false,
            block_extract: false,
        };
        unsafe { (self.get_system_info)(&mut info) };
        let name = unsafe { c_string(info.library_name) }.unwrap_or_else(|| "VxpEmu".to_owned());
        let version = unsafe { c_string(info.library_version) }.unwrap_or_default();
        if version.is_empty() {
            name
        } else {
            format!("{name} {version}")
        }
    }
}

fn dynamic_loader_error() -> String {
    unsafe {
        let error = dlerror();
        if error.is_null() {
            "unknown dynamic loader error".to_owned()
        } else {
            CStr::from_ptr(error).to_string_lossy().into_owned()
        }
    }
}

unsafe fn c_string(pointer: *const c_char) -> Option<String> {
    if pointer.is_null() {
        None
    } else {
        Some(CStr::from_ptr(pointer).to_string_lossy().into_owned())
    }
}

#[derive(Default)]
struct CallbackState {
    save_directory: Option<CString>,
    virtual_keypad: bool,
    landscape: bool,
    options_dirty: bool,
}

#[derive(Default)]
struct Framebuffer {
    width: u32,
    height: u32,
    pixels: Vec<u32>,
}

struct InputState {
    pad: [bool; 16],
    keyboard: HashMap<u32, bool>,
    analog: [i16; 4],
    pointer_x: i16,
    pointer_y: i16,
    pointer_pressed: bool,
}

impl Default for InputState {
    fn default() -> Self {
        Self {
            pad: [false; 16],
            keyboard: HashMap::new(),
            analog: [0; 4],
            pointer_x: 0,
            pointer_y: 0,
            pointer_pressed: false,
        }
    }
}

fn lock<T>(mutex: &Mutex<T>) -> MutexGuard<'_, T> {
    mutex.lock().unwrap_or_else(|poisoned| poisoned.into_inner())
}

fn callbacks() -> &'static Mutex<CallbackState> {
    static STATE: OnceLock<Mutex<CallbackState>> = OnceLock::new();
    STATE.get_or_init(|| Mutex::new(CallbackState::default()))
}

fn framebuffer() -> &'static Mutex<Framebuffer> {
    static FRAME: OnceLock<Mutex<Framebuffer>> = OnceLock::new();
    FRAME.get_or_init(|| Mutex::new(Framebuffer::default()))
}

fn input() -> &'static Mutex<InputState> {
    static INPUT: OnceLock<Mutex<InputState>> = OnceLock::new();
    INPUT.get_or_init(|| Mutex::new(InputState::default()))
}

unsafe extern "C" fn environment_callback(command: u32, data: *mut c_void) -> bool {
    match command {
        ENV_SET_PERFORMANCE_LEVEL | ENV_SET_INPUT_DESCRIPTORS | ENV_SET_VARIABLES => true,
        ENV_SET_PIXEL_FORMAT => {
            if data.is_null() {
                return false;
            }
            unsafe { *(data as *mut u32) == RETRO_PIXEL_FORMAT_RGB565 }
        }
        ENV_GET_VARIABLE => {
            if data.is_null() {
                return false;
            }
            let variable = unsafe { &mut *(data as *mut RetroVariable) };
            if variable.key.is_null() {
                return false;
            }
            let key = unsafe { CStr::from_ptr(variable.key) };
            if key.to_bytes() == b"vxpemu_virtual_keypad" {
                let state = lock(callbacks());
                variable.value = if state.virtual_keypad {
                    c"enabled".as_ptr() as *mut c_char
                } else {
                    c"disabled".as_ptr() as *mut c_char
                };
                true
            } else {
                false
            }
        }
        ENV_GET_VARIABLE_UPDATE => {
            if data.is_null() {
                return false;
            }
            let mut state = lock(callbacks());
            unsafe { *(data as *mut bool) = state.options_dirty };
            state.options_dirty = false;
            true
        }
        ENV_GET_SAVE_DIRECTORY => {
            if data.is_null() {
                return false;
            }
            let state = lock(callbacks());
            if let Some(directory) = state.save_directory.as_ref() {
                unsafe { *(data as *mut *const c_char) = directory.as_ptr() };
                true
            } else {
                false
            }
        }
        ENV_GET_HOST_ORIENTATION => {
            if data.is_null() {
                return false;
            }
            let state = lock(callbacks());
            unsafe { *(data as *mut u32) = u32::from(state.landscape) };
            true
        }
        ENV_SET_GEOMETRY => true,
        _ => false,
    }
}

unsafe extern "C" fn video_refresh_callback(
    data: *const c_void,
    width: u32,
    height: u32,
    pitch: usize,
) {
    if data.is_null() || width == 0 || height == 0 || width > 4096 || height > 4096 {
        return;
    }
    let row_bytes = width as usize * 2;
    if pitch < row_bytes {
        return;
    }
    let count = width as usize * height as usize;
    let mut pixels = Vec::with_capacity(count);
    let source_length = pitch * (height as usize - 1) + row_bytes;
    let rows = std::slice::from_raw_parts(data as *const u8, source_length);
    for row in 0..height as usize {
        let source = &rows[row * pitch..row * pitch + row_bytes];
        for pixel in source.chunks_exact(2) {
            let value = u16::from_le_bytes([pixel[0], pixel[1]]);
            let red = ((value >> 11) & 0x1f) as u32;
            let green = ((value >> 5) & 0x3f) as u32;
            let blue = (value & 0x1f) as u32;
            let red = (red << 3) | (red >> 2);
            let green = (green << 2) | (green >> 4);
            let blue = (blue << 3) | (blue >> 2);
            pixels.push(0xff00_0000 | (red << 16) | (green << 8) | blue);
        }
    }
    let mut frame = lock(framebuffer());
    frame.width = width;
    frame.height = height;
    frame.pixels = pixels;
}

unsafe extern "C" fn audio_sample_callback(_left: i16, _right: i16) {}

unsafe extern "C" fn audio_sample_batch_callback(_data: *const i16, frames: usize) -> usize {
    frames
}

unsafe extern "C" fn input_poll_callback() {}

unsafe extern "C" fn input_state_callback(
    _port: u32,
    device: u32,
    index: u32,
    id: u32,
) -> i16 {
    let state = lock(input());
    match device {
        RETRO_DEVICE_JOYPAD => state.pad.get(id as usize).copied().unwrap_or(false) as i16,
        RETRO_DEVICE_KEYBOARD => state.keyboard.get(&id).copied().unwrap_or(false) as i16,
        RETRO_DEVICE_ANALOG => {
            let component = if id == RETRO_ANALOG_X { 0 } else if id == RETRO_ANALOG_Y { 1 } else { return 0 };
            let stick = if index == 0 { 0 } else if index == 1 { 2 } else { return 0 };
            state.analog[stick + component]
        }
        RETRO_DEVICE_POINTER => match id {
            RETRO_POINTER_X => state.pointer_x,
            RETRO_POINTER_Y => state.pointer_y,
            RETRO_POINTER_PRESSED => state.pointer_pressed as i16,
            _ => 0,
        },
        _ => 0,
    }
}

struct Engine {
    api: CoreApi,
    loaded: bool,
}

static ENGINE: OnceLock<Mutex<Option<Engine>>> = OnceLock::new();

fn engine() -> &'static Mutex<Option<Engine>> {
    ENGINE.get_or_init(|| Mutex::new(None))
}

pub fn initialize(directory: &str) -> Result<(), String> {
    let api = CoreApi::load(directory)?;
    let new_engine = Engine { api, loaded: false };
    let mut slot = lock(engine());
    if let Some(previous) = slot.as_mut() {
        unsafe {
            if previous.loaded {
                (previous.api.unload_game)();
            }
            (previous.api.deinit)();
        }
    }
    *slot = Some(new_engine);
    Ok(())
}

fn with_engine<T>(operation: impl FnOnce(&mut Engine) -> T) -> Result<T, String> {
    let mut slot = lock(engine());
    let engine = slot
        .as_mut()
        .ok_or_else(|| "The Android emulator bridge is not initialized".to_owned())?;
    Ok(operation(engine))
}

pub fn load_game(
    path: &str,
    save_directory: &str,
    virtual_keypad: bool,
    persistence: bool,
    landscape: bool,
) -> Result<(), String> {
    let path_c = CString::new(path).map_err(|_| "The game path contains a NUL byte".to_owned())?;
    let save_c = if persistence {
        Some(
            CString::new(save_directory)
                .map_err(|_| "The save path contains a NUL byte".to_owned())?,
        )
    } else {
        None
    };
    {
        let mut state = lock(callbacks());
        state.save_directory = save_c;
        state.virtual_keypad = virtual_keypad;
        state.landscape = landscape;
        state.options_dirty = true;
    }
    with_engine(|engine| {
        unsafe {
            if engine.loaded {
                (engine.api.unload_game)();
            }
            engine.api.reset_and_register_callbacks();
            let game = RetroGameInfo {
                path: path_c.as_ptr(),
                data: ptr::null(),
                size: 0,
                meta: ptr::null(),
            };
            engine.loaded = (engine.api.load_game)(&game);
            if !engine.loaded {
                (engine.api.deinit)();
            }
        }
        if engine.loaded {
            Ok(())
        } else {
            Err(format!("The core could not load {path}"))
        }
    })?
}

pub fn unload_game() {
    if let Ok(()) = with_engine(|engine| {
        unsafe {
            if engine.loaded {
                (engine.api.unload_game)();
            }
            (engine.api.deinit)();
            engine.loaded = false;
        }
    }) {
        let mut frame = lock(framebuffer());
        *frame = Framebuffer::default();
    }
    lock(input()).pointer_pressed = false;
}

pub fn run_frame() -> bool {
    with_engine(|engine| {
        if !engine.loaded {
            return false;
        }
        unsafe { (engine.api.run)() };
        true
    })
    .unwrap_or(false)
}

pub fn reset_game() -> bool {
    with_engine(|engine| {
        if !engine.loaded {
            return false;
        }
        unsafe { (engine.api.reset)() };
        true
    })
    .unwrap_or(false)
}

pub fn set_virtual_keypad(enabled: bool) {
    let mut state = lock(callbacks());
    if state.virtual_keypad != enabled {
        state.virtual_keypad = enabled;
        state.options_dirty = true;
    }
}

pub fn set_landscape(landscape: bool) {
    lock(callbacks()).landscape = landscape;
}

pub fn set_pad(id: u32, pressed: bool) {
    if let Some(state) = lock(input()).pad.get_mut(id as usize) {
        *state = pressed;
    }
}

pub fn set_keyboard(id: u32, pressed: bool) {
    lock(input()).keyboard.insert(id, pressed);
}

pub fn set_analog(index: u32, axis: u32, value: i16) {
    let stick = match index {
        0 => 0,
        1 => 2,
        _ => return,
    };
    let component = match axis {
        RETRO_ANALOG_X => 0,
        RETRO_ANALOG_Y => 1,
        _ => return,
    };
    lock(input()).analog[stick + component] = value;
}

pub fn clear_input() {
    *lock(input()) = InputState::default();
}

pub fn set_pointer(x: i16, y: i16, pressed: bool) {
    let mut state = lock(input());
    state.pointer_x = x;
    state.pointer_y = y;
    state.pointer_pressed = pressed;
}

pub fn frame_dimensions() -> (u32, u32) {
    let frame = lock(framebuffer());
    (frame.width, frame.height)
}

/// Copy the latest ARGB frame into a direct Java `IntBuffer`.
///
/// # Safety
/// `destination` must point to at least `capacity` writable `u32` elements.
pub unsafe fn copy_frame(destination: *mut u32, capacity: usize) -> bool {
    let frame = lock(framebuffer());
    let count = frame.width as usize * frame.height as usize;
    if count == 0 || capacity < count || frame.pixels.len() < count {
        return false;
    }
    ptr::copy_nonoverlapping(frame.pixels.as_ptr(), destination, count);
    true
}

pub fn save_state(path: &str) -> Result<(), String> {
    with_engine(|engine| {
        if !engine.loaded {
            return Err("No game is running".to_owned());
        }
        let size = unsafe { (engine.api.serialize_size)() };
        if size < 24 || size > 64 * 1024 * 1024 {
            return Err("The core returned an invalid save-state size".to_owned());
        }
        let mut buffer = vec![0u8; size];
        let ok = unsafe { (engine.api.serialize)(buffer.as_mut_ptr().cast(), buffer.len()) };
        if !ok {
            return Err("The core could not create a save state".to_owned());
        }
        // The libretro buffer has a fixed capacity. The core's public format
        // stores the compressed payload length at bytes 16..20; trimming the
        // unused tail keeps state files small without changing their format.
        let payload_length = u32::from_le_bytes([
            buffer[16],
            buffer[17],
            buffer[18],
            buffer[19],
        ]) as usize;
        let used = 24usize.checked_add(payload_length)
            .filter(|end| *end <= buffer.len())
            .ok_or_else(|| "The core returned a malformed save-state payload".to_owned())?;
        std::fs::write(path, &buffer[..used])
            .map_err(|error| format!("Could not write save state: {error}"))
    })?
}

pub fn load_state(path: &str) -> Result<(), String> {
    let data = std::fs::read(path).map_err(|error| format!("Could not read save state: {error}"))?;
    if data.len() > 64 * 1024 * 1024 {
        return Err("The save-state file is too large".to_owned());
    }
    with_engine(|engine| {
        if !engine.loaded {
            return Err("No game is running".to_owned());
        }
        let ok = unsafe { (engine.api.unserialize)(data.as_ptr().cast(), data.len()) };
        if ok {
            Ok(())
        } else {
            Err("The save state is invalid or belongs to another game".to_owned())
        }
    })?
}

pub fn core_info() -> String {
    with_engine(|engine| engine.api.system_info()).unwrap_or_else(|_| "VxpEmu libretro core".to_owned())
}
