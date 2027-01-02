//! Opens the same film in each version of the game, and compares the same ticks of it with the ones of 1.21.1.

use std::collections::BTreeMap;
use std::env;
use std::fs;
use std::io::{BufReader, BufWriter, Read};
use std::path::{Path, PathBuf};
use std::process::Command;

use anyhow::{bail, Context, Result};
use clap::Args;
use flate2::read::GzDecoder;
use rayon::prelude::*;
use serde_json::json;
use walkdir::WalkDir;
use zip::ZipArchive;

use super::REFERENCE;
use crate::checks::start_client;
use crate::classpath::{libraries_of, normalize_slashes, target};

const WORLD: &str = "parity";
/// What the game writes by itself or nobody needs for a picture
const LEFT_OUT: [&str; 9] =
    ["session.lock", "backups", "cache", "export", "exports", "screenshots", "thumbnails", "model_previews", "mcp_token.txt"];
/// How far a channel of a pixel has to be to count, out of 255
const FAR: u8 = 32;
const WIDTH: u32 = 1280;
const HEIGHT: u32 = 720;

#[derive(Args, Clone)]
pub struct Pictures {
    /// The folder of the world, in run/saves. It is copied, and the copy is the one that is opened
    #[arg(long)]
    world: String,
    /// The films to open, with commas between them
    #[arg(long, value_delimiter = ',', required = true)]
    film: Vec<String>,
    /// The ticks to look at, with commas between them
    #[arg(long, value_delimiter = ',', default_value = "0,20,40")]
    ticks: Vec<u32>,
    /// The versions to open beside 1.21.1, with commas between them (all of them without it)
    #[arg(long, value_delimiter = ',')]
    versions: Vec<String>,
    /// The longest side of the pictures
    #[arg(long, default_value_t = 1024)]
    size: u32,
    /// Only compare the pictures that are there, without opening the game
    #[arg(long)]
    compare: bool,
    /// Only take the pictures of the version of --mc
    #[arg(long, hide = true)]
    take: bool,
}

struct Picture {
    width: usize,
    height: usize,
    pixels: Vec<[u8; 3]>,
}

impl Picture {
    fn read(file: &Path) -> Result<Picture> {
        let mut decoder = png::Decoder::new(BufReader::new(fs::File::open(file)?));
        decoder.set_transformations(png::Transformations::EXPAND | png::Transformations::STRIP_16);
        let mut reader = decoder.read_info()?;
        let mut data = vec![0; reader.output_buffer_size().context("The picture is too big")?];
        let info = reader.next_frame(&mut data)?;
        let step = info.color_type.samples();
        let pixels = data[..info.buffer_size()]
            .chunks_exact(step)
            .map(|p| if step < 3 { [p[0]; 3] } else { [p[0], p[1], p[2]] })
            .collect();
        Ok(Picture { width: info.width as usize, height: info.height as usize, pixels })
    }

    fn write(&self, file: &Path) -> Result<()> {
        fs::create_dir_all(file.parent().context("No folder")?)?;
        let mut encoder = png::Encoder::new(BufWriter::new(fs::File::create(file)?), self.width as u32, self.height as u32);
        encoder.set_color(png::ColorType::Rgb);
        encoder.set_depth(png::BitDepth::Eight);
        encoder.write_header()?.write_image_data(self.pixels.as_flattened())?;
        Ok(())
    }

    /// Whether nothing around that place of the other one looks like this pixel: an edge that moved by one is not a difference.
    fn differs(&self, other: &Picture, i: usize) -> bool {
        let (x, y) = (i % self.width, i / self.width);
        let near = |a: usize, most: usize| a.saturating_sub(1)..=(a + 1).min(most - 1);
        !near(y, self.height).any(|v| {
            near(x, self.width).any(|u| {
                let pixel = other.pixels[v * self.width + u];
                self.pixels[i].iter().zip(pixel).all(|(a, b)| a.abs_diff(b) <= FAR)
            })
        })
    }

    /// Where the two are not the same, looking from both sides.
    fn difference(&self, other: &Picture) -> Option<Vec<bool>> {
        ((self.width, self.height) == (other.width, other.height))
            .then(|| (0..self.pixels.len()).into_par_iter().map(|i| self.differs(other, i) || other.differs(self, i)).collect())
    }
}

/// The reference, the version and what is different between them, side by side.
fn side_by_side(a: &Picture, b: &Picture, different: &[bool]) -> Picture {
    let mut pixels = Vec::with_capacity(a.pixels.len() * 3);
    for y in 0..a.height {
        let row = y * a.width..(y + 1) * a.width;
        pixels.extend_from_slice(&a.pixels[row.clone()]);
        pixels.extend_from_slice(&b.pixels[row.clone()]);
        pixels.extend(row.map(|i| if different[i] { [255, 0, 80] } else { b.pixels[i].map(|c| c / 4) }));
    }
    Picture { width: a.width * 3, height: a.height, pixels }
}

fn folder(root: &Path) -> PathBuf {
    root.join("build/parity")
}

/// Copies what is new or changed, and leaves the rest of the folder as it is.
fn copy(from: &Path, to: &Path) -> Result<()> {
    let wanted = |name: &str| !LEFT_OUT.contains(&name);
    for entry in WalkDir::new(from).into_iter().filter_entry(|e| e.depth() == 0 || e.file_name().to_str().is_none_or(wanted)) {
        let entry = entry?;
        let place = to.join(entry.path().strip_prefix(from)?);
        if entry.file_type().is_dir() {
            fs::create_dir_all(&place)?;
            continue;
        }
        let meta = entry.metadata()?;
        let same = fs::metadata(&place).is_ok_and(|m| m.len() == meta.len() && m.modified().ok() >= meta.modified().ok());
        if !same {
            fs::copy(entry.path(), &place).with_context(|| format!("{}", entry.path().display()))?;
        }
    }
    Ok(())
}

/// The number of the version that last saved a world: an older game can not open it.
fn world_number(world: &Path) -> Result<i32> {
    let mut data = Vec::new();
    GzDecoder::new(fs::File::open(world.join("level.dat"))?).read_to_end(&mut data)?;
    let tag = b"\x03\x00\x0bDataVersion";
    let at = data.windows(tag.len()).position(|w| w == tag).context("level.dat does not say its version")? + tag.len();
    Ok(i32::from_be_bytes(data[at..at + 4].try_into()?))
}

fn game_number(root: &Path, version: &str) -> Result<i32> {
    for jar in libraries_of(root, version)? {
        let name = jar.file_name().and_then(|n| n.to_str()).unwrap_or("");
        if !name.contains("minecraft") {
            continue;
        }
        let Ok(mut zip) = ZipArchive::new(fs::File::open(&jar)?) else { continue };
        let Ok(mut file) = zip.by_name("version.json") else { continue };
        let mut text = String::new();
        file.read_to_string(&mut text)?;
        let data: serde_json::Value = serde_json::from_str(&text)?;
        if let Some(number) = data["world_version"].as_i64() {
            return Ok(number as i32);
        }
    }
    bail!("The game of {version} does not say its number")
}

/// The options of the player, without sound and without stopping when the window is behind another.
fn options(root: &Path, game: &Path) -> Result<()> {
    let mut lines: BTreeMap<String, String> = fs::read_to_string(root.join("run/options.txt"))
        .unwrap_or_default()
        .lines()
        .filter_map(|l| l.split_once(':').map(|(a, b)| (a.to_string(), b.to_string())))
        .collect();
    for (key, value) in [
        ("pauseOnLostFocus", "false"),
        ("soundCategory_master", "0.0"),
        ("fullscreen", "false"),
        ("maxFps", "60"),
        ("tutorialStep", "none"),
        ("onboardAccessibility", "false"),
        ("resourcePacks", "[]"),
    ] {
        lines.insert(key.into(), value.into());
    }
    /* The clouds end with the world in 1.21.1, and have a distance of their own in the later versions */
    let distance = lines.get("renderDistance").cloned().unwrap_or_else(|| "12".into());
    lines.insert("cloudRange".into(), distance);
    let text: String = lines.iter().map(|(a, b)| format!("{a}:{b}\n")).collect();
    Ok(fs::write(game.join("options.txt"), text)?)
}

/// Takes the pictures of the chosen version: it opens the game, and waits until it closes.
fn take(root: &Path, job: &Pictures) -> Result<()> {
    let version = target(root)?.version;
    let game = folder(root).join("game");
    let output = folder(root).join(&version);
    let world = game.join("saves").join(WORLD);

    /* Each version changes the world it opens, so each one gets its own copy */
    for old in [&world, &output] {
        if old.exists() {
            fs::remove_dir_all(old)?;
        }
    }
    copy(&root.join("run/saves").join(&job.world), &world)?;
    copy(&root.join("run/config/bbs"), &game.join("config/bbs"))?;
    options(root, &game)?;
    let order = json!({ "films": job.film, "ticks": job.ticks, "size": job.size, "output": normalize_slashes(&output) });
    fs::write(game.join("parity.json"), order.to_string())?;

    let arguments = format!(
        "--gameDir '{}' --quickPlaySingleplayer '{WORLD}' --width {WIDTH} --height {HEIGHT}",
        normalize_slashes(&game)
    );
    let source = root.join("tools/parity/ParityCapture.java");
    let closed = start_client(root, "ParityCapture", &[source], Some(&arguments))?;
    if let Ok(error) = fs::read_to_string(output.join("error.txt")) {
        bail!("{version}: {}", error.lines().take(3).collect::<Vec<_>>().join(" "));
    }
    if !closed {
        bail!("{version}: the game did not close well");
    }
    Ok(())
}

/// How much of a picture is different, and the picture that shows it.
fn compare(root: &Path, version: &str, film: &str, tick: u32) -> Result<String> {
    let read = |version: &str, pass: u32| Picture::read(&folder(root).join(version).join(film).join(format!("{tick}-{pass}.png")));
    let (a, again) = (read(REFERENCE, 0)?, read(REFERENCE, 1)?);
    let (b, other) = (read(version, 0)?, read(version, 1)?);
    let Some(mut different) = a.difference(&b) else {
        return Ok(format!("another size: {}x{} and {}x{}", a.width, a.height, b.width, b.height));
    };

    /* What changes between two pictures of the same tick in one version is random */
    let mut random = 0;
    for noise in [a.difference(&again), b.difference(&other)].into_iter().flatten() {
        for (place, moves) in different.iter_mut().zip(noise) {
            random += usize::from(moves);
            *place &= !moves;
        }
    }
    let part = |count: usize| count as f64 * 100.0 / different.len() as f64;
    let count = different.iter().filter(|d| **d).count();
    let file = folder(root).join("differences").join(version).join(film).join(format!("{tick}.png"));
    side_by_side(&a, &b, &different).write(&file)?;
    Ok(format!("{:6.2} % different, {:.2} % random   {}", part(count), part(random), normalize_slashes(file.strip_prefix(root)?)))
}

pub fn run(root: &Path, job: &Pictures, built: &[String]) -> Result<u8> {
    if job.take {
        return take(root, job).map(|()| 0);
    }
    let source = root.join("run/saves").join(&job.world);
    if !source.join("level.dat").exists() {
        bail!("There is no world in {}", source.display());
    }
    if let Some(unknown) = job.versions.iter().find(|v| !built.contains(v)) {
        bail!("Minecraft {unknown} is not one of {}", built.join(", "));
    }

    let wanted = |v: &&String| *v == REFERENCE || job.versions.is_empty() || job.versions.contains(v);
    let mut versions: Vec<&String> = built.iter().filter(wanted).collect();
    versions.sort_by_key(|v| *v != REFERENCE);
    let number = world_number(&source)?;
    let mut failed = false;
    let mut ready = Vec::new();
    for version in versions {
        if game_number(root, version)? < number {
            println!("{version}: left out, the world was saved by a newer game");
            continue;
        }
        if !job.compare {
            println!("{version}: taking its pictures...");
            let mut command = Command::new(env::current_exe()?);
            command.args(["--mc", version, "parity", "images", "--take", "--world", &job.world]);
            command.args(["--film", &job.film.join(","), "--size", &job.size.to_string()]);
            command.args(["--ticks", &job.ticks.iter().map(u32::to_string).collect::<Vec<_>>().join(",")]);
            if !command.current_dir(root).status()?.success() {
                failed = true;
                continue;
            }
        }
        ready.push(version);
    }

    for film in &job.film {
        for tick in &job.ticks {
            println!("\n{film}, tick {tick}");
            for version in ready.iter().filter(|v| **v != REFERENCE) {
                let text = compare(root, version, film, *tick).unwrap_or_else(|e| {
                    failed = true;
                    format!("it can not be compared: {e:#}")
                });
                println!("  {version:8} {text}");
            }
        }
    }
    println!("\nEach picture has {REFERENCE}, the version and where they are different.");
    Ok(u8::from(failed))
}
