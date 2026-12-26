//! Package inspection used by the Android library.
//!
//! The emulator itself lives in the separately packaged libretro core. This
//! module only uses the core's read-only package parser to retrieve the title
//! and its original packaged artwork for the game list.

use std::io::Cursor;
use std::path::Path;

use image::{DynamicImage, ImageFormat};
use vxpemu_core::{read_package_info, PackageInfo, ScreenSize};

pub struct InspectedPackage {
    pub name: String,
    pub kind: String,
    pub width: u16,
    pub height: u16,
    pub icon_png: Option<Vec<u8>>,
    pub error: Option<String>,
}

pub fn inspect(data: &[u8], file_name: &str) -> InspectedPackage {
    let fallback_name = Path::new(file_name)
        .file_stem()
        .and_then(|name| name.to_str())
        .filter(|name| !name.is_empty())
        .unwrap_or(file_name)
        .to_owned();
    let extension = Path::new(file_name)
        .extension()
        .and_then(|extension| extension.to_str());
    let info = match read_package_info(data, extension) {
        Ok(info) => info,
        Err(error) => {
            return InspectedPackage {
                name: fallback_name,
                kind: "Unknown package".to_owned(),
                width: 240,
                height: 320,
                icon_png: None,
                error: Some(error.to_string()),
            }
        }
    };

    let name = info
        .app_name
        .as_deref()
        .map(str::trim)
        .filter(|name| !name.is_empty())
        .map(str::to_owned)
        .unwrap_or(fallback_name);
    let size = ScreenSize::from_path(Path::new(file_name)).unwrap_or_default();
    let icon_png = find_icon(&info);
    InspectedPackage {
        name,
        kind: package_kind_name(info.kind).to_owned(),
        width: size.width,
        height: size.height,
        icon_png,
        error: None,
    }
}

fn package_kind_name(kind: vxpemu_core::PackageKind) -> &'static str {
    use vxpemu_core::PackageKind;
    match kind {
        PackageKind::RegularVxp => "VXP · ELF",
        PackageKind::CompressedVxp => "VXP · compressed",
        PackageKind::Elf => "VXP · ELF",
        PackageKind::LegacyAxf => "AXF · VRE 1.x",
    }
}

/// Find the most plausible application artwork in `.vm_res`.
///
/// Resource names vary between VRE/MRE toolchains. Score names rather than
/// hard-coding one title-specific name, then decode with the same image
/// formats supported by the core. The returned PNG contains the original
/// resource pixels; it is not a generated placeholder.
fn find_icon(info: &PackageInfo) -> Option<Vec<u8>> {
    let resource_bytes = info.resource_bytes();
    let mut candidates: Vec<(u32, String)> = info
        .resources
        .entries()
        .iter()
        .map(|resource| (icon_score(&resource.name), resource.name.clone()))
        .filter(|(score, _)| *score > 0)
        .collect();
    candidates.sort_by(|left, right| right.0.cmp(&left.0));

    for (_, name) in candidates {
        let Some(bytes) = info.resources.data(resource_bytes, &name) else {
            continue;
        };
        if bytes.len() < 8 || bytes.len() > 16 * 1024 * 1024 {
            continue;
        }
        if let Some(png) = decode_png(bytes) {
            return Some(png);
        }
    }
    None
}

fn icon_score(name: &str) -> u32 {
    let lower = name.to_ascii_lowercase();
    let mut score: u32 = 1;
    if lower.contains("applogo") {
        score += 100;
    } else if lower.contains("logo") {
        score += 80;
    } else if lower.contains("icon") {
        score += 60;
    }
    if lower.ends_with(".png") {
        score += 20;
    } else if lower.ends_with(".gif") {
        score += 12;
    } else if lower.ends_with(".jpg") || lower.ends_with(".jpeg") {
        score += 10;
    } else if lower.ends_with(".bmp") {
        score += 8;
    } else if lower.ends_with(".img") {
        score += 4;
    } else {
        return 0;
    }
    // Avoid selecting a large atlas when a dedicated icon is available.
    if lower.contains("atlas") || lower.contains("sprite") {
        score = score.saturating_sub(30);
    }
    score
}

fn decode_png(bytes: &[u8]) -> Option<Vec<u8>> {
    let decoded = image::load_from_memory(bytes).ok()?;
    let (width, height) = (decoded.width(), decoded.height());
    if width == 0 || height == 0 || width > 4096 || height > 4096 {
        return None;
    }
    let rgba = decoded.to_rgba8();
    let mut output = Cursor::new(Vec::<u8>::new());
    DynamicImage::ImageRgba8(rgba)
        .write_to(&mut output, ImageFormat::Png)
        .ok()?;
    Some(output.into_inner())
}

#[cfg(test)]
mod tests {
    use super::icon_score;

    #[test]
    fn prefers_application_logos() {
        assert!(icon_score("_VREAppLogo30.img") > icon_score("background.png"));
        assert!(icon_score("icon.png") > icon_score("sprite.png"));
    }
}
