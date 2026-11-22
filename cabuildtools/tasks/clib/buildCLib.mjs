import clibspawn from "../../lib/clibspawn.mjs";

export default function (context, args) {
	const caclib = process.env.CA_CACLIB;
	if (caclib) process.chdir(caclib);
	return clibspawn();
}
export const input = "cli";
