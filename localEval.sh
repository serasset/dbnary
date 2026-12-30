#!/usr/bin/env bash

## Diff the extraction of the local working copy against another version of dbnary.
## Pass options to dbnary commands in DBNARY_OPTS
## Pass list of models in EVAL_MODELS
## e.g. DBNARY_OPTS="--endolex=morphology" EVAL_MODELS="endolex morphology" ./localEval.sh en
## Options:
##   -v <branch>  version to compare with: origin/<branch> (default: develop)
##   -l           take <branch> from the local repository instead of gitlab (committed state only)
##   -o <url>     take <branch> from another repository
##   -d <dir>     dumps folder (default: ~/dev/wiktionary/dumps)
##   -s <n>       sample size (default: 10000)
##   -L / -D      skip the local / versus extraction (reuse the previous one)
##   -V           verbose
verbose=0
origin=git@gitlab.com:gilles.serasset/dbnary.git
versus=develop
dumps="${HOME}/dev/wiktionary/dumps"
passlocalupdate=0
passversusupdate=0
sample=10000

while getopts "s:o:v:lVLDd:" opt; do
  case $opt in
  V)
    verbose=1
    ;;
  v)
    versus="$OPTARG"
    ;;
  o)
    origin="$OPTARG"
    ;;
  l)
    origin="$(git rev-parse --show-toplevel)"
    ;;
  d)
    dumps="$(cd "$OPTARG" && pwd)" || exit 1
    ;;
  L)
    passlocalupdate=1
    ;;
  D)
    passversusupdate=1
    ;;
  s)
    sample="$OPTARG"
    ;;
  \?)
    echo "Invalid option: -$OPTARG" >&2
    exit 1
    ;;
  :)
    echo "Option -$OPTARG requires an argument." >&2
    exit 1
    ;;
  esac
done

shift $((OPTIND - 1))

set -e
set -v

NEXT_DIR="target/evaluation/ci-next-version"
PREVIOUS_DIR="target/evaluation/ci-previous-version"
SAMPLE_SIZE=${sample}
DUMPS=${dumps}

# link (or relink, when -d changes) the dumps folder into an evaluation dir
link_dumps() {
  mkdir -p "$1"
  [[ -d "$1/dumps" && ! -L "$1/dumps" ]] || ln -sfn "${DUMPS}" "$1/dumps"
}

if [[ "$passlocalupdate" = 0 ]]; then
  link_dumps "${NEXT_DIR}"

  if [ "$verbose" = 1 ]; then
    echo "Compiling local version"
  fi
  # no root clean (it would delete target/versus and target/evaluation), but drop stale jars
  rm -rf dbnary-commands/target/appassembler
  mvn package -DskipTests
  if [ "$verbose" = 1 ]; then
    echo "Extracting samples with local version"
  fi
  dbnary-commands/target/appassembler/bin/dbnary update --dir "${NEXT_DIR}" -v --no-compress --sample "$SAMPLE_SIZE" ${DBNARY_OPTS} "$@"
fi #$passlocalupdate
##### PREVIOUS VERSION

link_dumps "${PREVIOUS_DIR}"

if [[ $passversusupdate = 0 ]]; then
  if [ "$verbose" = 1 ]; then
    echo "Fetching origin/$versus from $origin"
  fi
  mkdir -p target/versus
  pushd target/versus
  [[ -d dbnary ]] || git clone "$origin"
  pushd dbnary
  # the same clone serves the local and gitlab repositories: always refetch the requested one
  git remote set-url origin "$origin"
  git fetch --prune origin
  git checkout --detach "origin/$versus"

  if [ "$verbose" = 1 ]; then
    echo "Compiling previous version"
  fi
  mvn clean package -DskipTests
  popd
  popd
  if [ "$verbose" = 1 ]; then
    echo "Extracting samples with previous version"
  fi
  target/versus/dbnary/dbnary-commands/target/appassembler/bin/dbnary update --dir ${PREVIOUS_DIR} -v --no-compress --sample "$SAMPLE_SIZE"  ${DBNARY_OPTS} "$@"
fi
[[ -d target/diffs ]] || mkdir -p target/diffs
for model in ${EVAL_MODELS}; do
  kaiko/extractor/compute_diffs.sh -m "$model" -f "${PREVIOUS_DIR}/extracts/ontolex/latest/" -t "${NEXT_DIR}/extracts/ontolex/latest/" -d "target/diffs" -x "dbnary-commands/target/appassembler/bin/rdfdiff" "$@" ||
    echo >&2 "Failed to compute differences for $model"
done
