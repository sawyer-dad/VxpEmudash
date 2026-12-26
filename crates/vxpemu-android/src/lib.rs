//! JNI entry points for the Android frontend.

mod libretro;
mod metadata;

use std::ffi::c_void;
use std::ptr;

use jni::objects::{JByteArray, JByteBuffer, JClass, JObject, JString, JValue};
use jni::sys::{jboolean, jbyteArray, jint, jobject, jstring, JNI_VERSION_1_6};
use jni::{JNIEnv, JavaVM};

fn java_string(env: &mut JNIEnv, value: String) -> jstring {
    env.new_string(value)
        .map(|string| string.into_raw())
        .unwrap_or(ptr::null_mut())
}

fn string_argument(env: &mut JNIEnv, value: &JString) -> String {
    env.get_string(value)
        .map(String::from)
        .unwrap_or_default()
}

fn result_string(env: &mut JNIEnv, result: Result<(), String>) -> jstring {
    java_string(env, result.err().unwrap_or_default())
}

#[no_mangle]
pub extern "system" fn JNI_OnLoad(_vm: JavaVM, _reserved: *mut c_void) -> jint {
    #[cfg(target_os = "android")]
    {
        let _ = android_logger::init_once(
            android_logger::Config::default()
                .with_max_level(log::Level::Debug)
                .with_tag("VxpEmu"),
        );
    }
    JNI_VERSION_1_6
}

#[no_mangle]
pub extern "system" fn Java_com_vxpemu_android_emulator_NativeBridge_nativeInitialize(
    mut env: JNIEnv,
    _class: JClass,
    directory: JString,
) -> jstring {
    let directory = string_argument(&mut env, &directory);
    result_string(&mut env, libretro::initialize(&directory))
}

#[no_mangle]
pub extern "system" fn Java_com_vxpemu_android_emulator_NativeBridge_nativeLoadGame(
    mut env: JNIEnv,
    _class: JClass,
    path: JString,
    save_directory: JString,
    virtual_keypad: jboolean,
    persistence: jboolean,
    landscape: jboolean,
) -> jstring {
    let path = string_argument(&mut env, &path);
    let save_directory = string_argument(&mut env, &save_directory);
    result_string(
        &mut env,
        libretro::load_game(
            &path,
            &save_directory,
            virtual_keypad != 0,
            persistence != 0,
            landscape != 0,
        ),
    )
}

#[no_mangle]
pub extern "system" fn Java_com_vxpemu_android_emulator_NativeBridge_nativeUnloadGame(
    _env: JNIEnv,
    _class: JClass,
) {
    libretro::unload_game();
}

#[no_mangle]
pub extern "system" fn Java_com_vxpemu_android_emulator_NativeBridge_nativeRunFrame(
    _env: JNIEnv,
    _class: JClass,
) -> jboolean {
    libretro::run_frame() as jboolean
}

#[no_mangle]
pub extern "system" fn Java_com_vxpemu_android_emulator_NativeBridge_nativeResetGame(
    _env: JNIEnv,
    _class: JClass,
) -> jboolean {
    libretro::reset_game() as jboolean
}

#[no_mangle]
pub extern "system" fn Java_com_vxpemu_android_emulator_NativeBridge_nativeSetVirtualKeypad(
    _env: JNIEnv,
    _class: JClass,
    enabled: jboolean,
) {
    libretro::set_virtual_keypad(enabled != 0);
}

#[no_mangle]
pub extern "system" fn Java_com_vxpemu_android_emulator_NativeBridge_nativeSetOrientation(
    _env: JNIEnv,
    _class: JClass,
    landscape: jboolean,
) {
    libretro::set_landscape(landscape != 0);
}

#[no_mangle]
pub extern "system" fn Java_com_vxpemu_android_emulator_NativeBridge_nativeSetPad(
    _env: JNIEnv,
    _class: JClass,
    id: jint,
    pressed: jboolean,
) {
    if id >= 0 {
        libretro::set_pad(id as u32, pressed != 0);
    }
}

#[no_mangle]
pub extern "system" fn Java_com_vxpemu_android_emulator_NativeBridge_nativeSetKeyboard(
    _env: JNIEnv,
    _class: JClass,
    id: jint,
    pressed: jboolean,
) {
    if id >= 0 {
        libretro::set_keyboard(id as u32, pressed != 0);
    }
}

#[no_mangle]
pub extern "system" fn Java_com_vxpemu_android_emulator_NativeBridge_nativeSetAnalog(
    _env: JNIEnv,
    _class: JClass,
    index: jint,
    axis: jint,
    value: jint,
) {
    if index >= 0 && axis >= 0 {
        libretro::set_analog(index as u32, axis as u32, value.clamp(-32767, 32767) as i16);
    }
}

#[no_mangle]
pub extern "system" fn Java_com_vxpemu_android_emulator_NativeBridge_nativeClearInput(
    _env: JNIEnv,
    _class: JClass,
) {
    libretro::clear_input();
}

#[no_mangle]
pub extern "system" fn Java_com_vxpemu_android_emulator_NativeBridge_nativeSetPointer(
    _env: JNIEnv,
    _class: JClass,
    x: jint,
    y: jint,
    pressed: jboolean,
) {
    libretro::set_pointer(x.clamp(-32767, 32767) as i16, y.clamp(-32767, 32767) as i16, pressed != 0);
}

#[no_mangle]
pub extern "system" fn Java_com_vxpemu_android_emulator_NativeBridge_nativeFrameWidth(
    _env: JNIEnv,
    _class: JClass,
) -> jint {
    libretro::frame_dimensions().0 as jint
}

#[no_mangle]
pub extern "system" fn Java_com_vxpemu_android_emulator_NativeBridge_nativeFrameHeight(
    _env: JNIEnv,
    _class: JClass,
) -> jint {
    libretro::frame_dimensions().1 as jint
}

#[no_mangle]
pub extern "system" fn Java_com_vxpemu_android_emulator_NativeBridge_nativeCopyFrame(
    mut env: JNIEnv,
    _class: JClass,
    buffer: JObject,
) -> jboolean {
    let buffer = JByteBuffer::from(buffer);
    let (width, height) = libretro::frame_dimensions();
    let count = width as usize * height as usize;
    let Ok(address) = env.get_direct_buffer_address(&buffer) else {
        return 0;
    };
    let Ok(capacity) = env.get_direct_buffer_capacity(&buffer) else {
        return 0;
    };
    if count == 0 || capacity < count.saturating_mul(4) {
        return 0;
    }
    unsafe { libretro::copy_frame(address as *mut u32, count) as jboolean }
}

#[no_mangle]
pub extern "system" fn Java_com_vxpemu_android_emulator_NativeBridge_nativeSaveState(
    mut env: JNIEnv,
    _class: JClass,
    path: JString,
) -> jstring {
    let path = string_argument(&mut env, &path);
    result_string(&mut env, libretro::save_state(&path))
}

#[no_mangle]
pub extern "system" fn Java_com_vxpemu_android_emulator_NativeBridge_nativeLoadState(
    mut env: JNIEnv,
    _class: JClass,
    path: JString,
) -> jstring {
    let path = string_argument(&mut env, &path);
    result_string(&mut env, libretro::load_state(&path))
}

#[no_mangle]
pub extern "system" fn Java_com_vxpemu_android_emulator_NativeBridge_nativeCoreInfo(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    java_string(&mut env, libretro::core_info())
}

#[no_mangle]
pub extern "system" fn Java_com_vxpemu_android_emulator_NativeBridge_nativeInspect(
    mut env: JNIEnv,
    _class: JClass,
    data: JByteArray,
    file_name: JString,
) -> jobject {
    let file_name = string_argument(&mut env, &file_name);
    let inspected = match env.convert_byte_array(&data) {
        Ok(data) => metadata::inspect(&data, &file_name),
        Err(error) => metadata::InspectedPackage {
            name: file_name,
            kind: "Unknown package".to_owned(),
            width: 240,
            height: 320,
            icon_png: None,
            error: Some(error.to_string()),
        },
    };

    let result = (|| -> Result<jobject, String> {
        let class = env
            .find_class("com/vxpemu/android/data/PackageMetadata")
            .map_err(|error| error.to_string())?;
        let name = env.new_string(inspected.name).map_err(|error| error.to_string())?;
        let kind = env.new_string(inspected.kind).map_err(|error| error.to_string())?;
        let error = env
            .new_string(inspected.error.unwrap_or_default())
            .map_err(|error| error.to_string())?;
        let icon = env
            .byte_array_from_slice(inspected.icon_png.as_deref().unwrap_or_default())
            .map_err(|error| error.to_string())?;
        let arguments = [
            (&name).into(),
            (&kind).into(),
            JValue::Int(i32::from(inspected.width)),
            JValue::Int(i32::from(inspected.height)),
            (&icon).into(),
            (&error).into(),
        ];
        env.new_object(
            class,
            "(Ljava/lang/String;Ljava/lang/String;II[BLjava/lang/String;)V",
            &arguments,
        )
        .map(|object| object.into_raw())
        .map_err(|error| error.to_string())
    })();
    result.unwrap_or(ptr::null_mut())
}
