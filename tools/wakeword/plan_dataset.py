"""Print the dataset collection plan. Records nothing by itself."""
POSITIVES = ["male and female speakers", "Pakistani English accents", "quiet and loud", "phone microphones at varied distance"]
NEGATIVES = ["similar words: daily, really, ideally, family", "television and conversation", "street and fan noise", "silence"]
if __name__ == "__main__":
    print("Positives:", "; ".join(POSITIVES)); print("Negatives:", "; ".join(NEGATIVES))
