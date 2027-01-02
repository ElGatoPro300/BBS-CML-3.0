//! Reads compiled Java classes: their members, their annotations and what their code calls, in order.

use anyhow::{bail, Context, Result};

pub const STATIC: u16 = 0x0008;
pub const ABSTRACT: u16 = 0x0400;
pub const SYNTHETIC: u16 = 0x1000;

#[derive(Clone, Debug, PartialEq, Eq, Hash)]
pub struct Member {
    pub owner: String,
    pub name: String,
    pub desc: String,
}

#[derive(Clone, Debug)]
pub enum Op {
    Call { to: Member, is_static: bool },
    Field { to: Member, put: bool, is_static: bool },
    /// A lambda or a method reference, with the method that it runs
    Lambda(Member),
    New(String),
    Int(i64),
    Float(f64),
    Text(String),
    Return,
    Other,
}

#[derive(Clone, Debug)]
pub enum Value {
    Text(String),
    Int(i64),
    Class(String),
    Note(Annotation),
    List(Vec<Value>),
    Other,
}

#[derive(Clone, Debug)]
pub struct Annotation {
    pub kind: String,
    pub values: Vec<(String, Value)>,
}

impl Annotation {
    /// The name of the annotation without its package
    pub fn short(&self) -> &str {
        self.kind.trim_end_matches(';').rsplit(['/', '$']).next().unwrap_or("")
    }

    pub fn get(&self, name: &str) -> Option<&Value> {
        self.values.iter().find(|(key, _)| key == name).map(|(_, value)| value)
    }

    pub fn texts(&self, name: &str) -> Vec<String> {
        match self.get(name) {
            Some(Value::Text(text)) => vec![text.clone()],
            Some(Value::List(list)) => list
                .iter()
                .filter_map(|v| if let Value::Text(t) = v { Some(t.clone()) } else { None })
                .collect(),
            _ => Vec::new(),
        }
    }

    pub fn text(&self, name: &str) -> Option<String> {
        self.texts(name).into_iter().next()
    }

    pub fn int(&self, name: &str) -> Option<i64> {
        if let Some(Value::Int(n)) = self.get(name) { Some(*n) } else { None }
    }

    pub fn notes(&self, name: &str) -> Vec<&Annotation> {
        match self.get(name) {
            Some(Value::Note(note)) => vec![note],
            Some(Value::List(list)) => list
                .iter()
                .filter_map(|v| if let Value::Note(n) = v { Some(n) } else { None })
                .collect(),
            _ => Vec::new(),
        }
    }
}

#[derive(Clone, Debug)]
pub struct Method {
    pub name: String,
    pub desc: String,
    pub access: u16,
    pub ops: Vec<Op>,
    pub notes: Vec<Annotation>,
    /// The annotations of each parameter, by their short names
    pub parameters: Vec<Vec<String>>,
}

impl Method {
    pub fn is_static(&self) -> bool {
        self.access & STATIC != 0
    }

    pub fn is_synthetic(&self) -> bool {
        self.access & SYNTHETIC != 0
    }
}

#[derive(Clone, Debug)]
pub struct Field {
    pub name: String,
    pub desc: String,
    pub access: u16,
    pub notes: Vec<Annotation>,
}

#[derive(Clone, Debug)]
pub struct Class {
    pub name: String,
    pub parent: Option<String>,
    pub interfaces: Vec<String>,
    pub methods: Vec<Method>,
    pub fields: Vec<Field>,
    pub notes: Vec<Annotation>,
}

#[derive(Clone, Debug)]
enum Entry {
    Utf8(String),
    Int(i64),
    Float(f64),
    Class(u16),
    Text(u16),
    Member(u16, u16),
    Pair(u16, u16),
    Handle(u16),
    Dynamic(u16),
    Empty,
}

struct Reader<'a> {
    data: &'a [u8],
    at: usize,
}

impl<'a> Reader<'a> {
    fn take(&mut self, count: usize) -> Result<&'a [u8]> {
        let end = self.at.checked_add(count).context("Broken class")?;
        let part = self.data.get(self.at..end).context("Truncated class")?;
        self.at = end;
        Ok(part)
    }

    fn u1(&mut self) -> Result<u8> {
        Ok(self.take(1)?[0])
    }

    fn u2(&mut self) -> Result<u16> {
        let b = self.take(2)?;
        Ok(u16::from_be_bytes([b[0], b[1]]))
    }

    fn u4(&mut self) -> Result<u32> {
        let b = self.take(4)?;
        Ok(u32::from_be_bytes([b[0], b[1], b[2], b[3]]))
    }

    fn u8(&mut self) -> Result<u64> {
        Ok(((self.u4()? as u64) << 32) | self.u4()? as u64)
    }
}

struct Pool(Vec<Entry>);

impl Pool {
    fn utf8(&self, index: u16) -> String {
        match self.0.get(index as usize) {
            Some(Entry::Utf8(text)) => text.clone(),
            _ => String::new(),
        }
    }

    fn class(&self, index: u16) -> String {
        match self.0.get(index as usize) {
            Some(Entry::Class(name)) => self.utf8(*name),
            _ => String::new(),
        }
    }

    fn member(&self, index: u16) -> Option<Member> {
        let Some(Entry::Member(owner, pair)) = self.0.get(index as usize) else {
            return None;
        };
        let Some(Entry::Pair(name, desc)) = self.0.get(*pair as usize) else {
            return None;
        };
        Some(Member { owner: self.class(*owner), name: self.utf8(*name), desc: self.utf8(*desc) })
    }

    fn constant(&self, index: u16) -> Op {
        match self.0.get(index as usize) {
            Some(Entry::Int(n)) => Op::Int(*n),
            Some(Entry::Float(n)) => Op::Float(*n),
            Some(Entry::Text(text)) => Op::Text(self.utf8(*text)),
            _ => Op::Other,
        }
    }
}

fn read_pool(r: &mut Reader) -> Result<Pool> {
    let count = r.u2()? as usize;
    let mut pool = vec![Entry::Empty; count];
    let mut i = 1;
    while i < count {
        let tag = r.u1()?;
        pool[i] = match tag {
            1 => {
                let length = r.u2()? as usize;
                Entry::Utf8(String::from_utf8_lossy(r.take(length)?).into_owned())
            }
            3 => Entry::Int(r.u4()? as i32 as i64),
            4 => Entry::Float(f32::from_bits(r.u4()?) as f64),
            5 => Entry::Int(r.u8()? as i64),
            6 => Entry::Float(f64::from_bits(r.u8()?)),
            7 => Entry::Class(r.u2()?),
            8 => Entry::Text(r.u2()?),
            9..=11 => Entry::Member(r.u2()?, r.u2()?),
            12 => Entry::Pair(r.u2()?, r.u2()?),
            15 => {
                r.u1()?;
                Entry::Handle(r.u2()?)
            }
            16 | 19 | 20 => {
                r.u2()?;
                Entry::Empty
            }
            17 | 18 => {
                let bootstrap = r.u2()?;
                r.u2()?;
                Entry::Dynamic(bootstrap)
            }
            _ => bail!("Unknown constant {tag}"),
        };
        /* A long and a double take two places */
        i += if tag == 5 || tag == 6 { 2 } else { 1 };
    }
    Ok(Pool(pool))
}

fn read_value(r: &mut Reader, pool: &Pool) -> Result<Value> {
    Ok(match r.u1()? {
        b's' => Value::Text(pool.utf8(r.u2()?)),
        b'B' | b'C' | b'I' | b'J' | b'S' | b'Z' => match pool.0.get(r.u2()? as usize) {
            Some(Entry::Int(n)) => Value::Int(*n),
            _ => Value::Other,
        },
        b'D' | b'F' => {
            r.u2()?;
            Value::Other
        }
        b'e' => {
            r.u2()?;
            Value::Text(pool.utf8(r.u2()?))
        }
        b'c' => Value::Class(pool.utf8(r.u2()?)),
        b'@' => Value::Note(read_annotation(r, pool)?),
        b'[' => {
            let count = r.u2()?;
            Value::List((0..count).map(|_| read_value(r, pool)).collect::<Result<_>>()?)
        }
        tag => bail!("Unknown annotation value {tag}"),
    })
}

fn read_annotation(r: &mut Reader, pool: &Pool) -> Result<Annotation> {
    let kind = pool.utf8(r.u2()?);
    let count = r.u2()?;
    let mut values = Vec::new();
    for _ in 0..count {
        let name = pool.utf8(r.u2()?);
        values.push((name, read_value(r, pool)?));
    }
    Ok(Annotation { kind, values })
}

fn read_annotations(data: &[u8], pool: &Pool) -> Result<Vec<Annotation>> {
    let mut r = Reader { data, at: 0 };
    let count = r.u2()?;
    (0..count).map(|_| read_annotation(&mut r, pool)).collect()
}

fn read_attributes<'a>(r: &mut Reader<'a>, pool: &Pool) -> Result<Vec<(String, &'a [u8])>> {
    let count = r.u2()?;
    (0..count)
        .map(|_| {
            let name = pool.utf8(r.u2()?);
            let length = r.u4()? as usize;
            Ok((name, r.take(length)?))
        })
        .collect()
}

fn notes_of(attributes: &[(String, &[u8])], pool: &Pool) -> Result<Vec<Annotation>> {
    let mut notes = Vec::new();
    for (name, data) in attributes {
        if name == "RuntimeVisibleAnnotations" || name == "RuntimeInvisibleAnnotations" {
            notes.extend(read_annotations(data, pool)?);
        }
    }
    Ok(notes)
}

fn read_code(data: &[u8], pool: &Pool, bootstraps: &[Vec<u16>]) -> Result<Vec<Op>> {
    let mut r = Reader { data, at: 4 };
    let length = r.u4()? as usize;
    let code = r.take(length)?;
    let mut r = Reader { data: code, at: 0 };
    let mut ops = Vec::new();

    while r.at < code.len() {
        let start = r.at;
        let op = r.u1()?;
        ops.push(match op {
            2..=8 => Op::Int(op as i64 - 3),
            9 | 10 => Op::Int(op as i64 - 9),
            11..=13 => Op::Float(op as f64 - 11.0),
            14 | 15 => Op::Float(op as f64 - 14.0),
            16 => Op::Int(r.u1()? as i8 as i64),
            17 => Op::Int(r.u2()? as i16 as i64),
            18 => {
                let index = r.u1()? as u16;
                pool.constant(index)
            }
            19 | 20 => pool.constant(r.u2()?),
            21..=25 | 54..=58 | 169 | 188 => {
                r.u1()?;
                Op::Other
            }
            132 => {
                r.take(2)?;
                Op::Other
            }
            153..=168 | 189 | 192 | 193 | 198 | 199 => {
                r.take(2)?;
                Op::Other
            }
            170 => {
                r.at = (start + 4) / 4 * 4;
                r.u4()?;
                let low = r.u4()? as i32;
                let high = r.u4()? as i32;
                r.take((high - low + 1) as usize * 4)?;
                Op::Other
            }
            171 => {
                r.at = (start + 4) / 4 * 4;
                r.u4()?;
                let pairs = r.u4()? as usize;
                r.take(pairs * 8)?;
                Op::Other
            }
            172..=177 => Op::Return,
            178..=181 => match pool.member(r.u2()?) {
                Some(to) => Op::Field { to, put: op == 179 || op == 181, is_static: op < 180 },
                None => Op::Other,
            },
            182..=185 => {
                let to = pool.member(r.u2()?);
                if op == 185 {
                    r.take(2)?;
                }
                match to {
                    Some(to) => Op::Call { to, is_static: op == 184 },
                    None => Op::Other,
                }
            }
            186 => {
                let index = r.u2()?;
                r.take(2)?;
                lambda(pool, bootstraps, index)
            }
            187 => Op::New(pool.class(r.u2()?)),
            196 => {
                let wide = r.u1()?;
                r.take(if wide == 132 { 4 } else { 2 })?;
                Op::Other
            }
            197 => {
                r.take(3)?;
                Op::Other
            }
            200 | 201 => {
                r.take(4)?;
                Op::Other
            }
            _ => Op::Other,
        });
    }
    Ok(ops)
}

fn lambda(pool: &Pool, bootstraps: &[Vec<u16>], index: u16) -> Op {
    let Some(Entry::Dynamic(bootstrap)) = pool.0.get(index as usize) else {
        return Op::Other;
    };
    bootstraps
        .get(*bootstrap as usize)
        .into_iter()
        .flatten()
        .find_map(|argument| match pool.0.get(*argument as usize) {
            Some(Entry::Handle(member)) => pool.member(*member),
            _ => None,
        })
        .map_or(Op::Other, Op::Lambda)
}

pub fn read(data: &[u8]) -> Result<Class> {
    let mut r = Reader { data, at: 0 };
    if r.u4()? != 0xCAFE_BABE {
        bail!("Not a class");
    }
    r.u4()?;
    let pool = read_pool(&mut r)?;
    r.u2()?;
    let name = pool.class(r.u2()?);
    let parent = Some(pool.class(r.u2()?)).filter(|p| !p.is_empty());
    let count = r.u2()?;
    let interfaces = (0..count).map(|_| Ok(pool.class(r.u2()?))).collect::<Result<_>>()?;

    let count = r.u2()?;
    let mut fields = Vec::new();
    for _ in 0..count {
        let access = r.u2()?;
        let name = pool.utf8(r.u2()?);
        let desc = pool.utf8(r.u2()?);
        let attributes = read_attributes(&mut r, &pool)?;
        fields.push(Field { name, desc, access, notes: notes_of(&attributes, &pool)? });
    }

    let count = r.u2()?;
    let mut raw = Vec::new();
    for _ in 0..count {
        let access = r.u2()?;
        let name = pool.utf8(r.u2()?);
        let desc = pool.utf8(r.u2()?);
        raw.push((access, name, desc, read_attributes(&mut r, &pool)?));
    }

    let attributes = read_attributes(&mut r, &pool)?;
    let mut bootstraps = Vec::new();
    if let Some((_, data)) = attributes.iter().find(|(name, _)| name == "BootstrapMethods") {
        let mut b = Reader { data, at: 0 };
        for _ in 0..b.u2()? {
            b.u2()?;
            let count = b.u2()?;
            bootstraps.push((0..count).map(|_| b.u2()).collect::<Result<Vec<_>>>()?);
        }
    }

    let mut methods = Vec::new();
    for (access, name, desc, attributes) in raw {
        let mut ops = Vec::new();
        let mut parameters = Vec::new();
        for (kind, data) in &attributes {
            if kind == "Code" {
                ops = read_code(data, &pool, &bootstraps).with_context(|| format!("In {name}{desc}"))?;
            } else if kind == "RuntimeVisibleParameterAnnotations" || kind == "RuntimeInvisibleParameterAnnotations" {
                let mut p = Reader { data, at: 0 };
                let count = p.u1()? as usize;
                parameters.resize(parameters.len().max(count), Vec::new());
                for parameter in parameters.iter_mut().take(count) {
                    for _ in 0..p.u2()? {
                        parameter.push(read_annotation(&mut p, &pool)?.short().to_string());
                    }
                }
            }
        }
        methods.push(Method { notes: notes_of(&attributes, &pool)?, name, desc, access, ops, parameters });
    }

    Ok(Class { name, parent, interfaces, methods, fields, notes: notes_of(&attributes, &pool)? })
}

/// The types of the parameters of a descriptor, and the one it gives back.
pub fn split_descriptor(desc: &str) -> (Vec<String>, String) {
    let end = desc.find(')').unwrap_or(0);
    let inner = desc.get(1..end).unwrap_or("").as_bytes();
    let mut types = Vec::new();
    let mut i = 0;
    while i < inner.len() {
        let start = i;
        while i < inner.len() && inner[i] == b'[' {
            i += 1;
        }
        if i < inner.len() && inner[i] == b'L' {
            while i < inner.len() && inner[i] != b';' {
                i += 1;
            }
        }
        i += 1;
        types.push(String::from_utf8_lossy(&inner[start..i.min(inner.len())]).into_owned());
    }
    (types, desc.get(end + 1..).unwrap_or("").to_string())
}
